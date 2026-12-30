package com.geo.neonblocks;
import java.util.*;
public class EngineTest {
    private static int checks;
    static void check(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static Engine fresh(){return new Engine(new Random(42));}
    public static void main(String[] args){
        Engine e=fresh();Set<Integer> bag=new HashSet<>();bag.add(e.type);for(int i=0;i<6;i++)bag.add(e.next(i));check(bag.size()==7,"seven bag");
        for(int t=0;t<7;t++)for(int r=0;r<4;r++){int[] sh=Engine.shape(t,r);Set<Integer> set=new HashSet<>();for(int c:sh){check(c>=0&&c<16,"valid shape");set.add(c);}check(set.size()==4,"unique blocks");}
        while(e.move(-1,0)){}check(!e.move(-1,0),"left wall");while(e.move(1,0)){}check(!e.move(1,0),"right wall");
        e=fresh();int old=e.type;check(e.hold(),"hold");check(e.hold==old,"held type");check(!e.hold(),"once per piece");e.hardDrop();check(!e.holdUsed,"hold resets");check(e.hold()&&e.type==old,"hold swap");
        e=fresh();int d=e.ghostY()-e.y;int score=e.score;e.hardDrop();check(e.score==score+2*d,"hard-drop scoring");int count=0;for(int[] row:e.board)for(int v:row)if(v>0)count++;check(count==4,"locks exactly four cells");
        e=fresh();e.type=0;e.rotation=1;e.x=2;e.y=16;int column=4;for(int r=16;r<20;r++)for(int c=0;c<10;c++)if(c!=column)e.board[r][c]=1;check(e.fits(e.type,e.rotation,e.x,e.y),"quad setup");Engine.Lock lock=e.lock();check(lock.count==4,"quad clear");check(e.lines==4&&e.score==800,"quad scoring");for(int[] row:e.board)for(int v:row)check(v==0,"empty after clear");
        e=fresh();e.lines=9;e.type=0;e.rotation=0;e.x=3;e.y=18;for(int c=0;c<10;c++)if(c<3||c>6)e.board[19][c]=1;long speed=e.gravityMs();lock=e.lock();check(lock.count==1&&e.level==2&&e.gravityMs()<speed,"level progression");
        e=fresh();e.type=5;e.rotation=0;e.x=3;e.y=3;check(e.rotate(1),"rotate CW");check(e.rotate(-1)&&e.rotation==0,"rotate CCW");
        e=fresh();e.type=5;e.rotation=0;e.x=3;e.y=-1;e.lock();check(e.gameOver,"top out");e.reset();check(!e.gameOver&&e.score==0&&e.level==1,"reset");
        Random rng=new Random(9);for(int game=0;game<60;game++){e=new Engine(new Random(game));for(int i=0;i<500&&!e.gameOver;i++){switch(rng.nextInt(8)){case 0:e.move(-1,0);break;case 1:e.move(1,0);break;case 2:e.rotate(1);break;case 3:e.rotate(-1);break;case 4:e.hold();break;case 5:e.softDrop();break;default:e.hardDrop();}if(!e.gameOver)check(e.fits(e.type,e.rotation,e.x,e.y),"active piece legal");for(int[] row:e.board)for(int v:row)if(v<0||v>7)throw new AssertionError("board bounds");}}
        System.out.println("PASS: "+checks+" assertions, including randomized gameplay.");
    }
}
