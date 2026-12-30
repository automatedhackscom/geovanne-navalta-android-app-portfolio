package com.geo.neonblocks;

import java.util.*;

/** Platform-independent falling-block rules; all mutation occurs on the UI thread. */
public final class Engine {
    public static final int W=10,H=20;
    // I,J,L,O,S,T,Z. Four orientations are generated in a 4x4 (I) or 3x3 frame.
    private static final int[][] BASE={{4,5,6,7},{0,4,5,6},{2,4,5,6},{1,2,5,6},{1,2,4,5},{1,4,5,6},{0,1,5,6}};
    private static final int[][][] SHAPES=new int[7][4][4];
    static {
        for(int t=0;t<7;t++) {
            SHAPES[t][0]=BASE[t].clone();
            for(int r=1;r<4;r++) for(int i=0;i<4;i++) {
                int p=SHAPES[t][r-1][i], x=p%4,y=p/4;
                SHAPES[t][r][i]=t==3?p:x*4+(t==0?3:2)-y;
            }
        }
    }
    public static int[] shape(int t,int r){return SHAPES[t][r&3].clone();}
    public final int[][] board=new int[H][W];
    private final Random random;
    private final ArrayDeque<Integer> queue=new ArrayDeque<>();
    public int type,rotation,x,y,hold=-1,score,lines,level=1,combo=-1;
    public boolean gameOver,holdUsed;
    public static final class Lock {
        public final int[] rows; public final int[][] before; public final int count; public final int gained;
        Lock(int[] rows,int[][] before,int gained){this.rows=rows;this.before=before;this.count=rows.length;this.gained=gained;}
    }
    public Engine(){this(new Random());}
    public Engine(Random random){this.random=random;reset();}
    public void reset(){for(int[] r:board)Arrays.fill(r,0);queue.clear();hold=-1;score=lines=0;level=1;combo=-1;gameOver=false;holdUsed=false;spawn(take());}
    private void fill(){while(queue.size()<7){List<Integer> bag=new ArrayList<>();for(int i=0;i<7;i++)bag.add(i);Collections.shuffle(bag,random);queue.addAll(bag);}}
    private int take(){fill();return queue.removeFirst();}
    public int next(int i){fill();int n=0;for(int t:queue){if(n++==i)return t;}throw new IndexOutOfBoundsException();}
    private void spawn(int t){type=t;rotation=0;x=3;y=-1;if(!fits(type,rotation,x,y))gameOver=true;}
    public boolean fits(int t,int r,int px,int py){for(int p:SHAPES[t][r&3]){int c=px+p%4,rr=py+p/4;if(c<0||c>=W||rr>=H||(rr>=0&&board[rr][c]!=0))return false;}return true;}
    public boolean move(int dx,int dy){if(gameOver||!fits(type,rotation,x+dx,y+dy))return false;x+=dx;y+=dy;return true;}
    public boolean rotate(int direction){if(gameOver||type==3)return false;int r=(rotation+direction+4)&3;int[][] kicks={{0,0},{-1,0},{1,0},{-2,0},{2,0},{0,-1},{-1,-1},{1,-1},{0,-2}};for(int[] k:kicks)if(fits(type,r,x+k[0],y+k[1])){rotation=r;x+=k[0];y+=k[1];return true;}return false;}
    public boolean hold(){if(gameOver||holdUsed)return false;int t=type;spawn(hold<0?take():hold);hold=t;holdUsed=true;return true;}
    public int ghostY(){int d=y;while(fits(type,rotation,x,d+1))d++;return d;}
    public boolean softDrop(){if(move(0,1)){score++;return true;}return false;}
    public Lock hardDrop(){if(gameOver)return null;int d=ghostY();score+=2*(d-y);y=d;return lock();}
    public Lock lock(){if(gameOver)return null;for(int p:SHAPES[type][rotation])if(y+p/4<0){gameOver=true;return null;}
        for(int p:SHAPES[type][rotation])board[y+p/4][x+p%4]=type+1;
        int[][] snapshot=new int[H][];for(int r=0;r<H;r++)snapshot[r]=board[r].clone();
        int[] full=new int[H];int count=0,write=H-1;
        for(int r=H-1;r>=0;r--){boolean complete=true;for(int v:board[r])if(v==0){complete=false;break;}if(complete)full[count++]=r;else {if(write!=r)System.arraycopy(board[r],0,board[write],0,W);write--;}}
        while(write>=0)Arrays.fill(board[write--],0);
        int gained=0;if(count>0){combo++;int[] points={0,100,300,500,800};gained=(points[Math.min(4,count)]+50*Math.max(0,combo))*level;score+=gained;lines+=count;level=1+lines/10;}else combo=-1;
        holdUsed=false;spawn(take());return new Lock(Arrays.copyOf(full,count),snapshot,gained);
    }
    public long gravityMs(){return Math.max(65,Math.round(800*Math.pow(0.83,level-1)));}
}
