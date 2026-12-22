/* Included only in the checked Android copy of src/profile.c.
 * No Java thread ever owns or frees a profile_queue. A stopped generation
 * cannot consume more requests or deliver stale login events to a new one. */
#include <android/log.h>
extern int mobile_network_generation(void);
extern int mobile_network_peer(int generation,int index,int socket_fd);
extern void mobile_network_interrupt(void);
extern void mobile_profile_gate(int allowed);
extern int create_profile_thread(lua_State *L);
extern void free_profile_thread(void);
static int profile_generation, displayed_generation;
static SDL_atomic_t profile_finished;

static int profile_current(void){
    return (profile_generation&1) && profile_generation==mobile_network_generation();
}
static int profile_watch(lua_State *L){
    int index=luaL_checkinteger(L,1), fd=luaL_checkinteger(L,2);
    lua_pushboolean(L,mobile_network_peer(profile_generation,index,fd));
    return 1;
}

/* Called on the owner thread by the regular event pump. Disabled means
 * no profile worker and no retry timer. Join only after the worker exited. */
static int network_changed(lua_State *L){
    if(main_profile && !profile_current() && SDL_AtomicGet(&profile_finished))
        free_profile_thread();
    int next=mobile_network_generation();
    if(main_profile && !profile_current()){
        if(displayed_generation&1){
            /* A normal off must only refresh the menu once. For a fast
             * off/on, invalidate old login data until its worker exits. */
            displayed_generation=(next&1)?0:next;
            lua_pushboolean(L,0);
            return 1;
        }
        return 0;
    }
    if(next==displayed_generation)return 0;
    if((next&1) && !main_profile){
        mobile_profile_gate(1);
        create_profile_thread(L);
        if(!main_profile)return 0;
    }
    displayed_generation=next;
    lua_pushboolean(L,next&1);
    return 1;
}
