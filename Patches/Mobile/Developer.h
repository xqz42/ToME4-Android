/* A short-lived, single-consumer request. No arbitrary key or code strings. */
static SDL_SpinLock dev_lock;
static int dev_sequence, dev_ticket, dev_request;
static Uint32 dev_posted;
static int dev_update(int mode, int changed) {
    int action=0;
    SDL_AtomicLock(&dev_lock);
    if(!mode || changed || (dev_ticket&7)!=mode){
        dev_sequence=dev_sequence%0x0fffffff+1;
        dev_ticket=mode?dev_sequence*8+mode:0;
        dev_request=0;
    }else if(dev_request){
        if(SDL_GetTicks()-dev_posted<2500)action=dev_request;
        dev_request=0;
    }
    SDL_AtomicUnlock(&dev_lock);
    return action;
}
JNIEXPORT jint JNICALL Java_org_tome_mobilelab_Game_developerAction(JNIEnv *env,jclass cls,jint ticket,jint action){
    (void)env;(void)cls;
    SDL_AtomicLock(&dev_lock);
    int state=dev_ticket&7, result=dev_ticket;
    if(action || ticket){
        if(ticket && ticket==dev_ticket && !dev_request &&
            (((state==1||state==2) && (action==1||action==2)) ||
             (state==4 && (action==3||action==4)))){
            dev_request=action;
            dev_posted=SDL_GetTicks();
        }else result=0;
    }
    SDL_AtomicUnlock(&dev_lock);
    return result;
}
static int developer_menu(lua_State *L){
    int mode=luaL_checkint(L,1);
    if(mode==-1)return call_android_ui(L,"openDesigner");
    if(mode==-2)return call_android_ui(L,"localChoicesSaved");
    if(mode<0 || mode>4)return luaL_error(L,"invalid developer command context");
    lua_pushinteger(L,dev_update(mobile_link?0:mode,lua_toboolean(L,2)));
    return 1;
}
