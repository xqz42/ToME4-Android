/* Publish exactly the visible Android bindings, in 3 groups of 28 bits
 * (positive exact integers on all of the game's Lua runtimes). */
static SDL_atomic_t hud_hidden;
static SDL_SpinLock binding_lock;
static int bindings[3];
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_skillLayout(JNIEnv *env,jclass cls,
    jint hidden,jint low,jint mid,jint high){
    (void)env; (void)cls;
    SDL_AtomicLock(&binding_lock);
    bindings[0]=low&0xfffffff;
    bindings[1]=mid&0xfffffff;
    bindings[2]=high&0xfffffff;
    SDL_AtomicSet(&hud_hidden,hidden&511);
    SDL_AtomicUnlock(&binding_lock);
}
static int skill_hud(lua_State *L){
    lua_pushinteger(L,SDL_AtomicGet(&hud_hidden));
    return 1;
}
static int detail_key;
static Uint32 detail_tick;
JNIEXPORT void JNICALL Java_org_tome_mobilelab_SkillDetail_request(JNIEnv *env,jclass cls,jint k){
    if(k<1||k>84)return;
    SDL_AtomicLock(&binding_lock);
    detail_key=k; detail_tick=SDL_GetTicks();
    SDL_AtomicUnlock(&binding_lock);
}
static int skill_bindings(lua_State *L){
    int mask[3];
    SDL_AtomicLock(&binding_lock);
    memcpy(mask,bindings,sizeof(mask));
    int inspect=(SDL_GetTicks()-detail_tick<1200)?detail_key:0;
    detail_key=0;
    SDL_AtomicUnlock(&binding_lock);
    for(int i=0;i<3;i++)lua_pushinteger(L,mask[i]);
    lua_pushinteger(L,inspect); return 4;
}
/* One-way display data, read only from the same mounted game archives as
 * Tiles. No device paths or Lua commands pass through the Android UI. */
static jbyteArray skill_png(JNIEnv *env,const char *name){
    jbyteArray image=NULL;
    size_t n=strlen(name);
    if(n>10 && n<512 && !strcmp(name+n-4,".png") && !strstr(name,"..") &&
       (!strncmp(name,"/data/gfx/",10) ||
        (!strncmp(name,"/data-",6) && strstr(name,"/gfx/")))){
        PHYSFS_File *f=PHYSFS_openRead(name);
        if(f){
            PHYSFS_sint64 len=PHYSFS_fileLength(f);
            if(len>=24 && len<=262144){
                unsigned char *data=malloc((size_t)len);
                if(data && PHYSFS_read(f,data,1,(unsigned)len)==len &&
                   !memcmp(data,"\x89PNG\r\n\x1a\n",8)){
                    image=(*env)->NewByteArray(env,(jsize)len);
                    if(image)(*env)->SetByteArrayRegion(env,image,0,(jsize)len,(const jbyte*)data);
                }
                free(data);
            }
            PHYSFS_close(f);
        }
    }
    /* An empty buffer clears an old image. Null means only the state changed. */
    return image || (*env)->ExceptionCheck(env) ? image : (*env)->NewByteArray(env,0);
}
static void skill_publish(int key,int state,const char *image){
    JNIEnv *env=SDL_AndroidGetJNIEnv();
    if(!env || (*env)->PushLocalFrame(env,6)<0)return;
    jobject activity=mobile_game_window(env);
    if(activity){
        jclass cls=(*env)->GetObjectClass(env,activity);
        jmethodID publish=(*env)->GetMethodID(env,cls,"publishSkillIcon","(II[B)V");
        if(publish){
            jbyteArray png=image ? skill_png(env,image) : NULL;
            if(!(*env)->ExceptionCheck(env))
                (*env)->CallVoidMethod(env,activity,publish,(jint)key,(jint)state,png);
        }
    }
    if((*env)->ExceptionCheck(env)){
        (*env)->ExceptionDescribe(env);
        (*env)->ExceptionClear(env);
        SDL_LogError(SDL_LOG_CATEGORY_APPLICATION,"Skill icon update failed for key %d",key);
    }
    (*env)->PopLocalFrame(env,NULL);
}
static int skill_icon(lua_State *L){
    int key=luaL_checkint(L,1),state=luaL_checkint(L,2);
    if(key>=-4096 && key<=84)skill_publish(key,state,luaL_optstring(L,3,NULL));
    return 0;
}
