/* Android UI changes the generation and interrupts I/O only. The owner of
 * the Lua state always closes the real sockets. A private dup prevents an fd
 * number recycled by another subsystem from being shut down by mistake. */
#include <pthread.h>
#include <sys/socket.h>
#include <unistd.h>

static SDL_atomic_t link_generation;
static pthread_mutex_t link_lock=PTHREAD_MUTEX_INITIALIZER;
static int peers[2]={-1,-1};
int mobile_network_generation(void){return SDL_AtomicGet(&link_generation);}

static void detach_peer(int index,int cancel){
    if(peers[index]>=0){
        if(cancel)shutdown(peers[index],SHUT_RDWR);
        close(peers[index]);
        peers[index]=-1;
    }
}
void mobile_network_interrupt(void){
    pthread_mutex_lock(&link_lock);
    for(int i=0;i<2;i++)detach_peer(i,1);
    pthread_mutex_unlock(&link_lock);
}
int mobile_network_peer(int generation,int index,int socket_fd){
    if(index<0||index>=2)return 0;
    pthread_mutex_lock(&link_lock);
    int live=(generation&1)&&generation==mobile_network_generation();
    if(live){
        detach_peer(index,0);
        if(socket_fd>=0){
            peers[index]=dup(socket_fd);
            live=peers[index]>=0;
        }
    }
    pthread_mutex_unlock(&link_lock);
    return live;
}
JNIEXPORT void JNICALL Java_org_tome_mobilelab_Game_profileNetwork(JNIEnv *env,jclass type,jboolean on){
    (void)env;(void)type;
    pthread_mutex_lock(&link_lock);
    if((mobile_network_generation()&1)!=(int)on){
        SDL_AtomicAdd(&link_generation,1);
        SDL_AtomicSet(&mobile_authed,0);
        SDL_AtomicSet(&link_phase,0);
        if(!on)for(int i=0;i<2;i++)detach_peer(i,1);
        __android_log_print(ANDROID_LOG_INFO,"Te4Profile","profile gate %s",on?"on":"off");
    }
    pthread_mutex_unlock(&link_lock);
}
