/* SDL 2.32 queues the same event after running event watchers. Mark only
 * the up event issued synchronously by our direct finger handler. A global
 * "last input mode" would incorrectly guard queued mouse and touchpad clicks. */
#define DIRECT_SOURCE 0x54450000u
static __thread Uint32 finger_release;
static SDL_atomic_t touch_epoch;
static Uint32 touch_serial,touch_time,touch_mode;
static int SDLCALL mark_finger(void *data, SDL_Event *e){
    (void)data;
    if(finger_release && e->type==SDL_MOUSEBUTTONUP && e->button.button==SDL_BUTTON_LEFT)
        e->button.which=DIRECT_SOURCE|finger_release;
    return 1;
}
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_fingerRelease(JNIEnv *env,jclass type,jint mode){
    (void)env;(void)type;
    if(mode<0)SDL_AtomicAdd(&touch_epoch,1);
    finger_release=mode>=1&&mode<=3?(Uint32)mode:0;
}

/* Only the engine thread reads the tag. Limit it to the mouse callback,
 * including the stock world map, minimap and map dialog. */
void tome_touch_event(SDL_Event *e){
    touch_mode=0;
    if(!e)return;
    if(e->type==SDL_MOUSEBUTTONUP||e->type==SDL_KEYDOWN||e->type==SDL_MOUSEWHEEL)
        touch_serial++;
    if(e->type==SDL_MOUSEBUTTONUP && e->button.button==SDL_BUTTON_LEFT &&
       (e->button.which & ~3u)==DIRECT_SOURCE){
        touch_time=e->button.timestamp;
        touch_mode=e->button.which & 3u;
    }
}
static int ground_touch(lua_State *L){
    if(lua_gettop(L)>0){
        if(!lua_toboolean(L,1))return call_android_ui(L,"dismissGroundTap");
        if(touch_mode==1||touch_mode==2)
            return call_android_ui(L,touch_mode==1?"confirmGroundTap":"blockedGroundTap");
        return 0;
    }
    lua_pushinteger(L,touch_mode);
    lua_pushnumber(L,touch_serial);
    lua_pushnumber(L,touch_time);
    lua_pushinteger(L,SDL_AtomicGet(&touch_epoch));
    return 4;
}
