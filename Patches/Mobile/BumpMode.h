/* A dialog can outlive its map, player or active party member. Only the
 * matching live game thread may consume its request. No input is replayed. */
static int call_android_ui(lua_State *,const char *);
static SDL_SpinLock bump_lock;
static int bump_generation, bump_ticket, bump_pending;
static Uint32 bump_last_tip;
static int bump_sync(int mode,int changed){
    int request=0;
    SDL_AtomicLock(&bump_lock);
    if(!mode){
        bump_ticket=bump_pending=0;
    }else if(changed || !bump_ticket || (bump_ticket&1)!=(mode==2)){
        bump_generation=bump_generation%0x3fffffff+1;
        bump_ticket=bump_generation*2+(mode==2);
        bump_pending=0;
        bump_last_tip=0;
    }else{
        request=bump_pending;
        bump_pending=0;
    }
    SDL_AtomicUnlock(&bump_lock);
    return request;
}
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_bumpMode(JNIEnv *env,jclass cls,jint ticket){
    (void)env;(void)cls;
    SDL_AtomicLock(&bump_lock);
    int current=bump_ticket;
    if(ticket){
        if(ticket==current && !bump_pending)bump_pending=1;
        else current=0;
    }
    SDL_AtomicUnlock(&bump_lock);
    return current;
}
static int bump_mode(lua_State *L){
    int mode=luaL_checkint(L,1);
    if(mode==-1){
        Uint32 now=SDL_GetTicks();
        if(bump_last_tip && now-bump_last_tip<6000)return 0;
        bump_last_tip=now;
        SDL_Log("ToME: hostile bump blocked by passive movement");
        return call_android_ui(L,"blockedBump");
    }
    if(mode==-2)return call_android_ui(L,"confirmPassiveMovement");
    if(mode<0 || mode>2)return luaL_error(L,"invalid movement mode");
    lua_pushboolean(L,bump_sync(mode,lua_toboolean(L,2)));
    return 1;
}
