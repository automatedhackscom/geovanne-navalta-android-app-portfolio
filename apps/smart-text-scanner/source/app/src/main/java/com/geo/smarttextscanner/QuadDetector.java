package com.geo.smarttextscanner;

/** Pure Java bounded connected-component document boundary heuristic. */
final class QuadDetector {
    static float[] detect(int[] p,int sw,int sh,int w,int h){
        if(p.length!=sw*sh||sw<2||sh<2||w<1||h<1)return null;
        int[] gray=new int[p.length];long sum=0;int lo=255,hi=0;
        for(int i=0;i<p.length;i++){int c=p[i];int g=(77*((c>>>16)&255)+150*((c>>>8)&255)+29*(c&255))/256;gray[i]=g;sum+=g;lo=Math.min(lo,g);hi=Math.max(hi,g);}
        if(hi-lo<45)return null;
        int threshold=Math.max(110,(int)(sum/p.length)+18);
        // Largest connected bright component rejects smaller reflections and text gaps.
        boolean[] seen=new boolean[p.length];int[] queue=new int[p.length],best=null;int bestN=0;
        for(int i=0;i<gray.length;i++){
            if(seen[i]||gray[i]<threshold)continue;
            int head=0,tail=1;queue[0]=i;seen[i]=true;
            while(head<tail){
                int v=queue[head++],x=v%sw,y=v/sw;
                int[] ns={x>0?v-1:-1,x<sw-1?v+1:-1,y>0?v-sw:-1,y<sh-1?v+sw:-1};
                for(int n:ns)if(n>=0&&!seen[n]&&gray[n]>=threshold){seen[n]=true;queue[tail++]=n;}
            }
            if(tail>bestN){bestN=tail;best=java.util.Arrays.copyOf(queue,tail);}
        }
        if(best==null||bestN<p.length*.15||bestN>p.length*.94)return null;
        int tl=best[0],tr=tl,br=tl,bl=tl;float minSum=Float.MAX_VALUE,maxSum=-Float.MAX_VALUE,minDiff=Float.MAX_VALUE,maxDiff=-Float.MAX_VALUE;
        for(int i:best){float x=(i%sw)/(float)sw,y=(i/sw)/(float)sh;
            if(x+y<minSum){minSum=x+y;tl=i;}if(x+y>maxSum){maxSum=x+y;br=i;}
            if(x-y>maxDiff){maxDiff=x-y;tr=i;}if(x-y<minDiff){minDiff=x-y;bl=i;}
        }
        float[] q=new float[8];int[] a={tl,tr,br,bl};
        for(int i=0;i<4;i++){q[2*i]=(a[i]%sw+.5f)*w/sw;q[2*i+1]=(a[i]/sw+.5f)*h/sh;}
        return valid(q,w,h)?q:null;
    }
    static boolean valid(float[] q,int w,int h){
        if(q==null||q.length!=8)return false;
        double area=0;
        for(int i=0;i<4;i++){int a=i*2,b=((i+1)%4)*2,c=((i+2)%4)*2;
            if(!Float.isFinite(q[a])||!Float.isFinite(q[a+1])||q[a]<0||q[a]>w||q[a+1]<0||q[a+1]>h)return false;
            float cross=(q[b]-q[a])*(q[c+1]-q[b+1])-(q[b+1]-q[a+1])*(q[c]-q[b]);
            if(cross<=0)return false;area+=q[a]*q[b+1]-q[b]*q[a+1];
        }
        return area/2>w*(double)h*.06;
    }
}
