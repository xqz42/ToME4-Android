/* Linked into the debuggable lab only. No intent, environment, socket or
 * external storage controls. This hook runs on the real ZIP worker, after
 * its first complete object and before the next one or central directory. */
#ifndef TOME_LAB
#error SaveFault.c belongs only to the private QA variant
#endif
#include <SDL.h>
#include <errno.h>
#include <fcntl.h>
#include <stdio.h>
#include <string.h>
#include <sys/stat.h>
#include <unistd.h>
#include "physfs.h"

#define MARK "/data/data/org.tome.mobileqa/files/.qa-save-"
static _Thread_local int full;

extern PHYSFS_sint64 __real_PHYSFS_write(PHYSFS_File *, const void *, PHYSFS_uint32, PHYSFS_uint32);
PHYSFS_sint64 __wrap_PHYSFS_write(PHYSFS_File *file,const void *p,PHYSFS_uint32 size,PHYSFS_uint32 n)
{
    if (full) {
        if (full == 1) fprintf(stderr,"[QAWriter] errno=%d size=%u count=%u\n",ENOSPC,size,n);
        full = 2;
        errno = ENOSPC;
        return -1;
    }
    return __real_PHYSFS_write(file,p,size,n);
}

void tome_qa_end_archive(void) { full = 0; }

static void gate(const char *path,int gap)
{
    static const char suffix[]="/game.teag.tmp";
    size_t len = strlen(path);
    int world=!strcmp(path,"/save//world.teaw.tmp");
    if (!gap && !world && (len < sizeof(suffix)-1 || strcmp(path+len-(sizeof(suffix)-1),suffix))) return;
    int fd = open(MARK "arm",O_RDONLY|O_NOFOLLOW|O_CLOEXEC|O_NONBLOCK);
    if (fd < 0) return;
    char mode[18] = {0};
    struct stat st;
    ssize_t n = fstat(fd,&st) || !S_ISREG(st.st_mode) ? -1 : read(fd,mode,sizeof mode-1);
    close(fd);
    if (n<1 || n>=sizeof mode-1) return;
    mode[strcspn(mode,"\r\n")] = 0;
    if (gap ? strcmp(mode,"pairgap") : world ? strcmp(mode,"worldfull") :
        (strcmp(mode,"pause") && strcmp(mode,"enospc"))) return;
    if (rename(MARK "arm",MARK "hit")) return;
    fprintf(stderr,"[QAWriter] %s mode=%s path=%s\n",gap?"between commits":"after first object",mode,path);
    if (!strcmp(mode,"enospc") || !strcmp(mode,"worldfull")) { full = 1; return; }
    Uint32 start=SDL_GetTicks();
    while (SDL_GetTicks()-start < 30000) {
        if (!unlink(MARK "release")) {
            fprintf(stderr,"[QAWriter] released\n");
            return;
        }
        SDL_Delay(20);
    }
    fprintf(stderr,"[QAWriter] pause expired\n");
}
void tome_qa_after_first(const char *path) { gate(path,0); }
void tome_qa_between_pair(const char *path) { gate(path,1); }
