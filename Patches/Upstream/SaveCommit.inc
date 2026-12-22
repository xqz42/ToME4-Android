/* The worker takes this lock immediately after waiting. Publish the marker
 * and count only if a wake was actually queued. A failed submission must
 * never turn up as a later job's receipt, even on direct native API retries. */
static int seal_batch(save_type *save, save_queue *end)
{
    SDL_mutexP(save->lock_iqueue);
    if (!save->worker_failed && save->submitted < UINT_MAX &&
            SDL_SemPost(save->wait_iqueue) == 0) {
        if (save->iqueue_tail) save->iqueue_tail->next = end;
        else save->iqueue_head = end;
        save->iqueue_tail = end;
        ++save->submitted;
        SDL_mutexV(save->lock_iqueue);
        return 1;
    }
    /* Retain sealed jobs, including a job currently being consumed. */
    save_queue *last = NULL;
    for (save_queue *p = save->iqueue_head; p; p = p->next)
        if (!p->zfname) last = p;
    save_queue *discard = last ? last->next : save->iqueue_head;
    if (last) last->next = NULL;
    else save->iqueue_head = NULL;
    save->iqueue_tail = last;
    SDL_mutexV(save->lock_iqueue);
    while (discard) {
        save_queue *next = discard->next;
        free(discard->zfname); free(discard->filename);
        free(discard->payload); free(discard);
        discard = next;
    }
    free(end);
    return 0;
}

/* Each batch ends with an explicit marker. Only the worker owns zip handles.
 * A producer may already be filling the next batch when this one is flushed. */
static void close_archive(zipFile zf, save_queue *receipt, const char *failure)
{
    if (zf && zipClose(zf, NULL) != ZIP_OK && !failure)
        failure = "archive close";
#ifdef TOME_LAB
    extern void tome_qa_end_archive(void);
    tome_qa_end_archive();
#endif
    /* Do not publish any member until its entire sealed batch is known. */
    receipt->failure = failure;
    receipt->next = NULL;
}

static int player_tmp(const char *path)
{
    const char *slot = !strncmp(path,"/save/",6) ? path+6 : NULL;
    const char *end = slot ? strchr(slot,'/') : NULL;
    return end && end != slot && !strcmp(end,"/game.teag.tmp");
}

#ifdef __ANDROID__
extern int tome_save_checkpoint(const char *,int);
#endif

static void publish_archive(save_queue *receipt, int paired)
{
    const char *failure = receipt->failure;
    char *path = receipt->zfname;
    size_t len = strlen(path);
    if (len > 4 && !strcmp(path + len - 4, ".tmp")) {
        /* Keep the final name even on a refusal so Lua can match the receipt
         * to its waiter. Never unlink the previous playable checkpoint. */
        char *source = failure || paired ? NULL : strdup(path);
        path[len - 4] = 0;
        if (!failure && !paired && !source) failure = "commit allocation";
#ifdef __ANDROID__
        if (source && (!strcmp(path, "/save//world.teaw") ||
                (len>=14 && !strcmp(path+len-14, "/game.teag")))) {
            if (tome_save_checkpoint(path,-1)<0)
                failure = "checkpoint rotation";
        }
#endif
        if (!failure && source && !PHYSFS_rename(source, path)) failure = "rename";
        free(source);
    }
    if (failure) fprintf(stderr, "[Save] save commit failed (%s) %s\n", failure, path);
    else printf("Saved zipname %s\n", path);
    push_save_return(receipt, failure);
}

/* game.teag and world.teaw describe one snapshot. A full disk in either
 * archive must fail both receipts, including their Lua completion hooks. */
static void publish_batch(save_queue *head)
{
    save_queue *game = NULL, *world = NULL;
    int games = 0, worlds = 0;
    for (save_queue *q = head; q; q = q->next) {
        if (player_tmp(q->zfname)) { game = q; ++games; }
        if (!strcmp(q->zfname,"/save//world.teaw.tmp")) { world = q; ++worlds; }
    }
    int pair = games == 1 && worlds == 1;
    if (games && worlds && !pair) {
        for (save_queue *q=head; q; q=q->next)
            if (player_tmp(q->zfname) || !strcmp(q->zfname,"/save//world.teaw.tmp"))
                q->failure = "ambiguous save pair";
    }
    int published = 0;
    if (pair) {
        if (game->failure || world->failure) {
            if (!game->failure) game->failure = "companion write";
            if (!world->failure) world->failure = "companion write";
        }
#ifdef __ANDROID__
        char *path = game->zfname;
        size_t at = strlen(path)-4;
        path[at] = 0;
        if (game->failure) {
            if (tome_save_checkpoint(path,-5)<0)
                fprintf(stderr,"[MobileSave] could not isolate refused staging files\n");
        } else if (tome_save_checkpoint(path,-2) != 1) {
            world->failure = game->failure = "stage pair";
        } else {
#ifdef TOME_LAB
            extern void tome_qa_between_pair(const char *);
            tome_qa_between_pair(path);
#endif
            if (tome_save_checkpoint(path,-3) != 1)
                world->failure = game->failure = "commit pair";
            else published = 1;
        }
        path[at] = '.';
#endif
    }
    while (head) {
        save_queue *next = head->next;
        head->next = NULL;
        publish_archive(head, published && (player_tmp(head->zfname) ||
                        !strcmp(head->zfname,"/save//world.teaw.tmp")));
        head = next;
    }
}

static const char *write_entry(zipFile zf, save_queue *q)
{
    if (q->payload_len > UINT_MAX) return "entry length";
    zip_fileinfo zi = {0};
    if (zipOpenNewFileInZip3(zf, q->filename, &zi, NULL, 0, NULL, 0, NULL,
            Z_DEFLATED, 4, 0, -MAX_WBITS, DEF_MEM_LEVEL, Z_DEFAULT_STRATEGY,
            NULL, 0) != ZIP_OK) return "entry open";
    int rc = zipWriteInFileInZip(zf, q->payload, (unsigned int)q->payload_len);
    int closed = zipCloseFileInZip(zf);
    return rc != ZIP_OK ? "entry write" : closed != ZIP_OK ? "entry close" : NULL;
}

int thread_save(void *data)
{
    save_type *save = (save_type *)data;
    for (;;) {
        /* A failed shutdown post must not strand an idle thread during VM
         * teardown. No speculative flush on timeout or on wait failure. */
        int wake = SDL_SemWaitTimeout(save->wait_iqueue, 500);
        SDL_mutexP(save->lock_iqueue);
        if (wake != 0 && wake != SDL_MUTEX_TIMEDOUT) {
            save->worker_failed = 1;
            SDL_mutexV(save->lock_iqueue);
            fprintf(stderr, "[Save] worker wait failed: %s\n", SDL_GetError());
            return 1;
        }
        int work = wake == 0 && save->submitted != 0;
        int stop = !save->running && save->submitted == 0;
        if (work) --save->submitted;
        SDL_mutexV(save->lock_iqueue);
        if (stop) return 0;
        if (!work) continue;
        zipFile zf = NULL;
        save_queue *receipt = NULL;
        save_queue *head = NULL, **tail = &head;
        const char *failure = NULL;
        for (;;) {
            save_queue *q = pop_save();
            if (!q || !q->zfname) {
                if (receipt) close_archive(zf, receipt, failure);
                if (!q) for (save_queue *p=head; p; p=p->next) p->failure = "missing batch end";
                publish_batch(head);
                free(q);
                break;
            }
            if (!receipt || strcmp(receipt->zfname, q->zfname)) {
                if (receipt) close_archive(zf, receipt, failure);
                receipt = q;
                *tail = receipt;
                tail = &receipt->next;
                receipt->next = NULL;
                printf("Saving zipname %s\n", q->zfname);
                failure = NULL;
#ifdef __ANDROID__
                if ((player_tmp(q->zfname) || !strcmp(q->zfname,"/save//world.teaw.tmp")) &&
                    tome_save_checkpoint("/save//world.teaw",-4) != 1)
                    failure = "prior pair unfinished";
#endif
                zf = failure ? NULL : zipOpen(q->zfname, APPEND_STATUS_CREATE);
                if (!failure && !zf) failure = "archive open";
            }
            if (!failure) failure = write_entry(zf, q);
#ifdef TOME_LAB
            if (!failure && q == receipt) {
                extern void tome_qa_after_first(const char *);
                tome_qa_after_first(q->zfname);
            }
#endif
            free(q->payload);
            free(q->filename);
            if (q == receipt) {
                q->payload = q->filename = NULL;
            } else {
                free(q->zfname);
                free(q);
            }
        }
    }
}

/* Called by the SDL main thread with no further producers. The worker
 * consumes only sealed batches. Never commit a half-serialized archive. */
void tome_save_shutdown(void)
{
    save_type *save = main_save;
    if (!save) return;
    int status = 0, pending = 0, receipts = 0;
    if (save->thread) {
        SDL_mutexP(save->lock_iqueue);
        save->running = FALSE;
        SDL_mutexV(save->lock_iqueue);
        if (SDL_SemPost(save->wait_iqueue) != 0)
            fprintf(stderr, "[Save] shutdown signal failed: %s\n", SDL_GetError());
        SDL_WaitThread(save->thread, &status);
    }
    while (save->iqueue_head) {
        save_queue *q = save->iqueue_head;
        save->iqueue_head = q->next;
        free(q->payload);
        free(q->zfname);
        free(q->filename);
        free(q);
        ++pending;
    }
    while (save->oqueue_head) {
        save_queue *q = save->oqueue_head;
        save->oqueue_head = q->next;
        fprintf(stderr, "[Save] unclaimed receipt %s: %s\n",
                q->zfname, q->failure ? q->failure : "committed");
        free(q->zfname);
        free(q);
        ++receipts;
    }
    if (save->wait_iqueue) SDL_DestroySemaphore(save->wait_iqueue);
    if (save->lock_iqueue) SDL_DestroyMutex(save->lock_iqueue);
    if (save->lock_oqueue) SDL_DestroyMutex(save->lock_oqueue);
    main_save = NULL;
    free(save);
    printf("[MobileSave] joined worker status=%d pending=%d receipts=%d\n",
           status, pending, receipts);
}
