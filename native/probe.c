/* Read-only transport milestone. No game or debugger access. */
#define _POSIX_C_SOURCE 200809L
#include <arpa/inet.h>
#include <errno.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <strings.h>
#include <sys/socket.h>
#include <sys/time.h>
#include <unistd.h>

static void reply(int fd, const char *status, const char *body) {
    char out[1024];
    int n = snprintf(out,sizeof out,"HTTP/1.1 %s\r\nContent-Type: application/json\r\nCache-Control: no-store\r\nConnection: close\r\nContent-Length: %zu\r\n\r\n%s",status,strlen(body),body);
    if(n<0 || (size_t)n>=sizeof out) return;
    for(int off=0;off<n;) { ssize_t k=send(fd,out+off,(size_t)(n-off),0); if(k<=0) return; off+=(int)k; }
}
static int token_match(const char *a,const char *b) {
    size_t n=strlen(a), m=strlen(b); if(n!=m) return 0;
    unsigned diff=0; for(size_t i=0;i<n;i++) diff|=(unsigned char)a[i]^(unsigned char)b[i]; return diff==0;
}
static void handle(int fd,const char *token) {
    char buf[4097], expected[256]; size_t used=0;
    struct timeval timeout={3,0};
    setsockopt(fd,SOL_SOCKET,SO_RCVTIMEO,&timeout,sizeof timeout);
    setsockopt(fd,SOL_SOCKET,SO_SNDTIMEO,&timeout,sizeof timeout);
    buf[0]=0;
    while(!strstr(buf,"\r\n\r\n") && used<sizeof buf-1) {
        ssize_t n=recv(fd,buf+used,sizeof buf-1-used,0); if(n<=0) return;
        used+=(size_t)n; buf[used]=0;
    }
    char *end=strstr(buf,"\r\n\r\n");
    if(!end) { reply(fd,"400 Bad Request","{\"error\":\"invalid headers\"}"); return; }
    *end=0;
    char *line=strstr(buf,"\r\n"); if(!line) { reply(fd,"401 Unauthorized","{\"error\":\"pairing required\"}"); return; }
    *line=0; line+=2; int valid=0, count=0;
    snprintf(expected,sizeof expected,"Bearer %s",token);
    while(line && *line) {
        char *next=strstr(line,"\r\n"); if(next) *next=0;
        if(!strncasecmp(line,"Authorization: ",15)) { count++; valid=token_match(line+15,expected); }
        line=next?next+2:NULL;
    }
    if(count!=1 || !valid) { reply(fd,"401 Unauthorized","{\"error\":\"pairing required\"}"); return; }
    if(!strcmp(buf,"GET /api/v1/status HTTP/1.1") || !strcmp(buf,"GET /api/v1/status HTTP/1.0")) {
        reply(fd,"200 OK","{\"mode\":\"native-probe\",\"ps5_connected\":false,\"state\":{},\"last_action\":null,\"adapter_ready\":false}");
    } else if(!strcmp(buf,"POST /api/v1/command HTTP/1.1") || !strcmp(buf,"POST /api/v1/command HTTP/1.0")) {
        reply(fd,"503 Service Unavailable","{\"error\":\"Leonida adapter not implemented\"}");
    } else reply(fd,"404 Not Found","{\"error\":\"not found\"}");
}
int main(int argc,char **argv) {
    if(argc<2 || argc>3 || strlen(argv[1])<24 || strlen(argv[1])>128 || strspn(argv[1],"ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_")!=strlen(argv[1])) {
        fprintf(stderr,"Usage: %s TOKEN [--lan]; use a random URL-safe token (24-128 chars).\n",argv[0]); return 2;
    }
    int lan=argc==3 && !strcmp(argv[2],"--lan"); if(argc==3 && !lan) return 2;
    signal(SIGPIPE,SIG_IGN);
    int server=socket(AF_INET,SOCK_STREAM,0); if(server<0) { perror("socket"); return 1; }
    int yes=1; setsockopt(server,SOL_SOCKET,SO_REUSEADDR,&yes,sizeof yes);
    struct sockaddr_in addr={0}; addr.sin_family=AF_INET; addr.sin_port=htons(8765); addr.sin_addr.s_addr=htonl(lan?INADDR_ANY:INADDR_LOOPBACK);
    if(bind(server,(struct sockaddr*)&addr,sizeof addr)<0 || listen(server,8)<0) { perror("bind/listen"); close(server); return 1; }
    fprintf(stderr,"Read-only probe on %s:8765; no game adapter\n",lan?"0.0.0.0":"127.0.0.1");
    for(;;) { int fd=accept(server,NULL,NULL); if(fd<0) { if(errno==EINTR) continue; perror("accept"); break; } handle(fd,argv[1]); close(fd); }
    close(server); return 1;
}
