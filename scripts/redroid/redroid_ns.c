typedef unsigned long U;
static long sys(long n,long a,long b,long c,long d,long e,long f){register long x0 __asm__("x0")=a,x1 __asm__("x1")=b,x2 __asm__("x2")=c,x3 __asm__("x3")=d,x4 __asm__("x4")=e,x5 __asm__("x5")=f,x8 __asm__("x8")=n;__asm__ volatile("svc #0":"+r"(x0):"r"(x1),"r"(x2),"r"(x3),"r"(x4),"r"(x5),"r"(x8):"memory");return x0;}
static void S(const char*s){long n=0;while(s[n])n++;sys(64,2,(long)s,n,0,0,0);}
static void putnum(long v,char *b){int i=0;char t[24];int neg=v<0;if(neg)v=-v;if(!v)t[i++]='0';while(v){t[i++]='0'+v%10;v/=10;}if(neg)*b++='-';while(i)*b++=t[--i];*b=0;}
#define CLONE_NEWNS 0x00020000
#define CLONE_NEWPID 0x20000000
#define CLONE_NEWUTS 0x04000000
#define CLONE_NEWIPC 0x08000000
#define MS_REC 16384
#define MS_PRIVATE (1<<18)
#define PIDFILE "/data/local/tmp/redroid/container.pid"
void _start(void){
    long r=sys(97,CLONE_NEWNS|CLONE_NEWPID|CLONE_NEWUTS|CLONE_NEWIPC,0,0,0,0,0);
    if(r<0){S("ns: unshare failed\n");sys(93,1,0,0,0,0,0);}
    long p=sys(220,17,0,0,0,0,0); /* fork */
    if(p<0){S("ns: fork failed\n");sys(93,2,0,0,0,0,0);}
    if(p>0){
        char buf[32]; putnum(p,buf);
        /* record host pid for kill switch */
        long fd=sys(56,-100,(long)PIDFILE,577,0644,0,0); /* O_WRONLY|O_CREAT|O_TRUNC */
        if(fd>=0){long n=0;while(buf[n])n++;sys(64,fd,(long)buf,n,0,0,0);sys(57,fd,0,0,0,0,0);}
        /* best effort: put container in memcg */
        long cg=sys(56,-100,(long)"/dev/memcg/redroid/cgroup.procs",1,0,0,0);
        if(cg>=0){long n=0;while(buf[n])n++;sys(64,cg,(long)buf,n,0,0,0);sys(57,cg,0,0,0,0,0);}
        /* watchdog: 7 天兜底（可用 stop-redroid.sh 随时手动 kill；memcg 1.5GiB 仍限内存） */
        int st=0; int done=0;
        for(int i=0;i<3024000;i++){
            long w=sys(260,p,(long)&st,1,0,0,0); /* wait4 WNOHANG */
            if(w==p||w<0){done=1;break;}
            long ts[2]={0,200000000L}; sys(101,(long)ts,0,0,0,0,0); /* nanosleep 200ms */
        }
        if(!done){
            S("ns: watchdog timeout (7d), killing container\n");
            sys(129,p,9,0,0,0,0); /* kill SIGKILL */
            sys(260,p,(long)&st,0,0,0,0);
        }
        {
            char out[64]; int k=0; out[k++]='s'; out[k++]='t'; out[k++]='a'; out[k++]='t'; out[k++]='u'; out[k++]='s'; out[k++]='=';
            putnum(st,out+k);
            long fd2=sys(56,-100,(long)"/data/local/tmp/redroid/exit.status",577,0644,0,0);
            if(fd2>=0){long n=0;while(out[n])n++;sys(64,fd2,(long)out,n,0,0,0);sys(57,fd2,0,0,0,0,0);}
        }
        sys(93,0,0,0,0,0,0);
    }
    /* child: make root mount private, then exec launcher script */
    r=sys(40,(long)"none",(long)"/",0,MS_PRIVATE|MS_REC,0,0);
    if(r<0){S("ns: make-private failed\n");sys(93,3,0,0,0,0,0);}
    char *argv[]={"sh","/data/local/tmp/redroid/start-redroid.sh",0};
    char *envp[]={"PATH=/system/bin:/system/xbin:/vendor/bin:/sbin","HOME=/data/local/tmp/redroid",0};
    sys(221,(long)"/system/bin/sh",(long)argv,(long)envp,0,0,0);
    S("ns: exec sh failed\n");
    sys(93,4,0,0,0,0,0);
}
