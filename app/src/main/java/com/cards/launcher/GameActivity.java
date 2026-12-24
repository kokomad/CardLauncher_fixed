package com.cards.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.graphics.*;
import android.view.*;
import android.content.Context;
import android.graphics.drawable.BitmapDrawable;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.Vibrator;
import android.os.Build;
import java.util.*;

/** Bubble Shooter mini-game integrated into Royal Cards launcher. */
public class GameActivity extends Activity {
  @Override public void onCreate(Bundle b) { super.onCreate(b); getWindow().setFlags(1024,1024); gameView = new GameView(this); setContentView(gameView); }
  @Override public void onBackPressed() { finish(); }
  @Override protected void onDestroy() { if (gameView != null) gameView.release(); super.onDestroy(); }
  GameView gameView;

  class GameView extends View {
    final Paint p = new Paint(3);
    final int[] colors = {0xFFFF3658,0xFF31C978,0xFF348DFF,0xFFFFC447,0xFFB05BFF};
    final int rows=9, cols=10;
    int[][] grid = new int[rows][cols];
    Random random = new Random();
    Bitmap bg;
    SoundPool sounds;
    int sndShoot, sndPop, sndCombo, sndSwap, sndLevel, sndOver;
    final ArrayList<Particle> particles = new ArrayList<>();
    final Random fxRandom = new Random();
    float shake = 0f;
    long lastFrame = 0;
    int combo = 0;
    class Particle { float x,y,vx,vy,life,size; int color; Particle(float x,float y,int color){this.x=x;this.y=y;this.color=color;vx=(fxRandom.nextFloat()-.5f)*radius*.30f;vy=(fxRandom.nextFloat()-.85f)*radius*.34f;life=.65f+fxRandom.nextFloat()*.45f;size=radius*(.07f+fxRandom.nextFloat()*.12f);} }
    void release(){ if(sounds!=null){sounds.release();sounds=null;} }
    void sound(int id){ if(sounds!=null && id!=0) try{sounds.play(id,0.75f,0.75f,1,0,1f);}catch(Exception ignored){} }
    void vibrate(int ms){ try{Vibrator v=(Vibrator)getSystemService(VIBRATOR_SERVICE);if(v!=null&&v.hasVibrator()){if(Build.VERSION.SDK_INT>=26)v.vibrate(android.os.VibrationEffect.createOneShot(ms,90));else v.vibrate(ms);}}catch(Exception ignored){} }
    void burst(float x,float y,int color,int count){for(int i=0;i<count;i++)particles.add(new Particle(x,y,color)); rings.add(new Ring(x,y,color)); if(particles.size()>180)particles.subList(0,particles.size()-180).clear(); if(rings.size()>12)rings.remove(0);}
    void initSounds(){AudioAttributes a=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();sounds=new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(a).build();sndShoot=sounds.load(GameActivity.this,R.raw.shoot,1);sndPop=sounds.load(GameActivity.this,R.raw.pop,1);sndCombo=sounds.load(GameActivity.this,R.raw.combo,1);sndSwap=sounds.load(GameActivity.this,R.raw.swap,1);sndLevel=sounds.load(GameActivity.this,R.raw.level,1);sndOver=sounds.load(GameActivity.this,R.raw.gameover,1);}

    int parity=0;
    float boardLeft, radius, cellX, top, shooterX, shooterY, aimX, aimY;
    final ArrayList<Ring> rings = new ArrayList<>();
    class Ring { float x,y,r,life; int color; Ring(float x,float y,int color){this.x=x;this.y=y;this.color=color;r=radius*.3f;life=1f;} }
    int current, next, score=0, level=1, shots=0;
    int bombCount=3, lightningCount=3, rainbowCount=3, selectedPower=0;
    boolean aiming=false, paused=false, gameOver=false;
    String message="اسحب للتصويب ثم ارفع إصبعك";

    GameView(Context c) {
      super(c); setLayerType(View.LAYER_TYPE_SOFTWARE,null);
      try { bg=BitmapFactory.decodeResource(getResources(), R.drawable.game_royal_bg); } catch(Exception ignored) {}
      level=GameActivity.this.getPreferences(0).getInt("level",1);score=GameActivity.this.getPreferences(0).getInt("score",0);resetBoard(); current=random.nextInt(colors.length); next=random.nextInt(colors.length); initSounds();
    }
    void resetBoard(){ parity=0; for(int r=0;r<rows;r++) for(int c=0;c<cols;c++) grid[r][c]=(r<5 || (r==5 && c%3!=0))?random.nextInt(colors.length):-1; }
    @Override protected void onDraw(Canvas c) {
      super.onDraw(c); float w=getWidth(),h=getHeight();
      if(bg!=null){ p.setAlpha(255); c.drawBitmap(bg,null,new Rect(0,0,(int)w,(int)h),p); }
      else { c.drawColor(0xFF19070B); p.setShader(new LinearGradient(0,0,w,h,0xFF3B0914,0xFF090F2A,Shader.TileMode.CLAMP)); c.drawRect(0,0,w,h,p); p.setShader(null); }
      cellX=Math.min(w/(cols+.5f),h*.056f); radius=cellX*.48f; boardLeft=(w-cellX*(cols+.5f))/2;
      boolean shaking=shake>0.1f;
      if(shaking){c.save();float sx=(fxRandom.nextFloat()-.5f)*shake,sy=(fxRandom.nextFloat()-.5f)*shake;c.translate(sx,sy);shake*=.78f;} top=h*.16f; shooterX=w/2; shooterY=h*.78f;
      drawHud(c,w); drawBoard(c); drawShooter(c); drawPowerups(c,w,h);
      if(aiming && !paused && !gameOver) drawAim(c);
      drawParticles(c); drawRings(c);
      drawAmbient(c,w,h);
      if(shaking)c.restore();
      if(!particles.isEmpty()||!rings.isEmpty()||shake>0.1f){long now=System.currentTimeMillis();if(now-lastFrame>16){updateParticles();drawRingsUpdate();lastFrame=now;}postInvalidateOnAnimation();}
      if(paused || gameOver){ p.setColor(0xCC09040A); c.drawRect(0,0,w,h,p); panel(c,w*.12f,h*.38f,w*.88f,h*.61f); text(c,paused?"اللعبة متوقفة":"انتهت اللعبة",w/2,h*.46f,w*.07f,0xFFFFE6A0); text(c,"النقاط: "+score,w/2,h*.51f,w*.045f,Color.WHITE); text(c,paused?"اضغط للمتابعة":"اضغط للبدء من جديد",w/2,h*.56f,w*.035f,0xFFFFD36A); }
      else text(c,message,w/2,h*.875f,w*.030f,0xFFFFD98A);
    }
    void drawAmbient(Canvas c,float w,float h){
      p.setStyle(Paint.Style.FILL);for(int i=0;i<18;i++){float x=(i*97.3f+31)%w,y=(i*173.7f+top*2)%(h*.72f);int alpha=(int)(35+35*(.5+.5*Math.sin(System.currentTimeMillis()/500.0+i)));p.setColor((alpha<<24)|0x00D8F5FF);c.drawCircle(x,y,1.4f,p);}
    }
    void drawParticles(Canvas c){for(Particle a:particles){p.setColor(((int)(Math.max(0,Math.min(1,a.life))*255)<<24)|(a.color&0x00FFFFFF));p.setShadowLayer(a.size*.8f,0,0,a.color);c.drawCircle(a.x,a.y,a.size,p);p.clearShadowLayer();}}
    void drawRings(Canvas c){for(Ring r:rings){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(Math.max(2,radius*.08f*r.life));p.setColor(((int)(r.life*190)<<24)|(r.color&0x00FFFFFF));c.drawCircle(r.x,r.y,r.r,p);p.setStyle(Paint.Style.FILL);}}
    void drawPowerups(Canvas c,float w,float h){String[] icons={"💣","ϟ","✦"};String[] labels={"قنبلة "+bombCount,"صاعقة "+lightningCount,"سحر "+rainbowCount};float y=h*.925f;float bw=w*.27f;for(int i=0;i<3;i++){float x=w*(.17f+i*.33f);float l=x-bw/2;panel(c,l,y-radius*.8f,l+bw,y+radius*.95f);text(c,icons[i],x,y-radius*.08f,radius*.78f,0xFFFFD66B);text(c,labels[i],x,y+radius*.7f,radius*.34f,selectedPower==i+1?0xFF7CFFB0:0xFFFFE6A0);if(selectedPower==i+1){p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3);p.setColor(0xFF7CFFB0);c.drawRoundRect(l,y-radius*.8f,l+bw,y+radius*.95f,22,22,p);p.setStyle(Paint.Style.FILL);}}}
    void drawRingsUpdate(){Iterator<Ring> it=rings.iterator();while(it.hasNext()){Ring r=it.next();r.r+=radius*.42f;r.life-=.075f;if(r.life<=0)it.remove();}}
    void updateParticles(){Iterator<Particle> it=particles.iterator();while(it.hasNext()){Particle a=it.next();a.x+=a.vx;a.y+=a.vy;a.vy+=.035f;a.life-=.035f;if(a.life<=0)it.remove();}}
    void drawHud(Canvas c,float w){
      panel(c,w*.035f,top*.12f,w*.965f,top*.83f);
      text(c,"المستوى  "+level,w*.19f,top*.58f,w*.055f,0xFFFFE6A0);
      text(c,"النقاط  "+score,w*.51f,top*.58f,w*.06f,Color.WHITE);
      text(c,"الأفضل  "+GameActivity.this.getPreferences(0).getInt("best",0),w*.75f,top*.58f,w*.035f,0xFFFFE6A0);
      p.setColor(0xFF173A73); c.drawCircle(w*.91f,top*.48f,radius*1.25f,p); text(c,"Ⅱ",w*.91f,top*.56f,radius,Color.WHITE);
    }
    void panel(Canvas c,float l,float t,float r,float b){ p.setShader(new LinearGradient(l,t,r,b,0xFF153C76,0xFF07152F,Shader.TileMode.CLAMP)); c.drawRoundRect(l,t,r,b,22,22,p); p.setShader(null); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(4); p.setColor(0xFFFFD36A); c.drawRoundRect(l,t,r,b,22,22,p); p.setStyle(Paint.Style.FILL); }
    void text(Canvas c,String s,float x,float y,float size,int color){ p.setColor(color); p.setTextSize(size); p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD)); p.setTextAlign(Paint.Align.CENTER); c.drawText(s,x,y,p); }
    void bubble(Canvas c,float x,float y,float r,int color){
      // Soft halo, glass body, metallic rim and twin specular highlights.
      p.setColor(color);p.setAlpha(75);p.setShadowLayer(r*.42f,0,0,color);c.drawCircle(x,y,r*.94f,p);p.clearShadowLayer();p.setAlpha(255);
      p.setShader(new RadialGradient(x-r*.32f,y-r*.38f,r*1.5f,new int[]{0xFFFFFFFF,color,darken(color)},new float[]{0,.35f,1},Shader.TileMode.CLAMP)); c.drawCircle(x,y,r,p); p.setShader(null);
      p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(2,r*.12f)); p.setShader(new LinearGradient(x-r,y-r,x+r,y+r,0xFFFFF1B7,0xFF9B641E,Shader.TileMode.CLAMP)); c.drawCircle(x,y,r,p); p.setShader(null);p.setStyle(Paint.Style.FILL);
      p.setColor(0xBFFFFFFF); c.drawCircle(x-r*.31f,y-r*.35f,r*.18f,p);
      p.setColor(0x55FFFFFF); c.drawCircle(x+r*.28f,y+r*.30f,r*.09f,p);
    }
    int darken(int color){ return Color.rgb((int)(Color.red(color)*.48),(int)(Color.green(color)*.48),(int)(Color.blue(color)*.55)); }
    void drawBoard(Canvas c){
      for(int r=0;r<rows;r++) for(int col=0;col<cols;col++) if(grid[r][col]>=0){ float x=bubbleX(r,col); float y=bubbleY(r); bubble(c,x,y,radius,colors[grid[r][col]]); }
    }
    void drawShooter(Canvas c){
      p.setShader(new LinearGradient(shooterX-radius*2,shooterY-radius*2,shooterX+radius*2,shooterY+radius*2,0xFFFFE9A0,0xFF815018,Shader.TileMode.CLAMP)); c.drawRoundRect(shooterX-radius*1.75f,shooterY-radius*1.7f,shooterX+radius*1.75f,shooterY+radius*1.5f,radius,radius,p); p.setShader(null);
      bubble(c,shooterX,shooterY-radius*.35f,radius*1.05f,colors[current]); bubble(c,shooterX+radius*2.1f,shooterY+radius*.9f,radius*.65f,colors[next]);
      text(c,"تبديل",shooterX+radius*2.1f,shooterY+radius*2.0f,radius*.38f,0xFFFFE6A0);
    }
    void drawAim(Canvas c){
      Path path=new Path(); trace(aimX,aimY,path);
      p.setColor(0xCCFFFFFF); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(3); c.drawPath(path,p); p.setStyle(Paint.Style.FILL);
    }
    // مسار واحد يستخدمه خط التصويب والإطلاق معاً
    float[] trace(float tx,float ty,Path path){
      float x=shooterX,y=shooterY-radius, dx=tx-x, dy=ty-y; if(dy>-radius*.6f)dy=-radius*.6f;
      float d=(float)Math.hypot(dx,dy); dx/=d; dy/=d; path.moveTo(x,y);
      for(int step=0;step<600;step++){
        x+=dx*radius*.3f; y+=dy*radius*.3f;
        if(x<radius){x=radius;dx=Math.abs(dx);path.lineTo(x,y);} if(x>getWidth()-radius){x=getWidth()-radius;dx=-Math.abs(dx);path.lineTo(x,y);}
        if(y<=bubbleY(0))break;
        boolean hit=false;
        for(int r=0;r<rows&&!hit;r++)for(int col=0;col<cols;col++)if(grid[r][col]>=0&&Math.hypot(x-bubbleX(r,col),y-bubbleY(r))<radius*1.8f){hit=true;break;}
        if(hit)break;
      }
      path.lineTo(x,y); return new float[]{x,y};
    }
    // الجيران الستة الحقيقيون في الشبكة السداسية
    List<int[]> neighbors(int r,int c){
      int a=((r+parity)&1)==1?0:-1;
      int[][] all={{r,c-1},{r,c+1},{r-1,c+a},{r-1,c+a+1},{r+1,c+a},{r+1,c+a+1}};
      List<int[]> out=new ArrayList<>();
      for(int[] n:all)if(n[0]>=0&&n[0]<rows&&n[1]>=0&&n[1]<cols)out.add(n);
      return out;
    }
    boolean attachable(int r,int c){ if(r==0)return true; for(int[] n:neighbors(r,c))if(grid[n[0]][n[1]]>=0)return true; return false; }
    @Override public boolean onTouchEvent(android.view.MotionEvent e){
      float x=e.getX(),y=e.getY();
      if(e.getAction()==MotionEvent.ACTION_DOWN){ if(paused||gameOver){ if(gameOver){score=0;level=1;shots=0;GameActivity.this.getPreferences(0).edit().putInt("score",0).putInt("level",1).apply();bombCount=3;lightningCount=3;rainbowCount=3;selectedPower=0;resetBoard();gameOver=false;current=random.nextInt(5);next=random.nextInt(5);} paused=false; invalidate();return true; }
        if(y<top*.95f && x>getWidth()*.78f){paused=true;invalidate();return true;}
        if(y>getHeight()*.88f){int idx=(int)(x/getWidth()*3);if(idx>=0&&idx<3){int available=idx==0?bombCount:idx==1?lightningCount:rainbowCount;if(available>0){selectedPower=selectedPower==idx+1?0:idx+1;message=selectedPower==0?"تم إلغاء الأداة":"اختر موقع التأثير على اللوحة";}else message="لا توجد شحنات متبقية";invalidate();return true;}}
        if(selectedPower>0 && y>=top && y<shooterY-radius*2){usePower(x,y);invalidate();return true;}
        if(y>shooterY-radius*2 && x>shooterX+radius*1.2f && x<shooterX+radius*3.1f){int t=current;current=next;next=t;sound(sndSwap);vibrate(12);invalidate();return true;}
        aiming=true;aimX=x;aimY=y;invalidate();return true;
      }
      if(e.getAction()==MotionEvent.ACTION_MOVE && aiming){aimX=x;aimY=y;invalidate();return true;}
      if(e.getAction()==MotionEvent.ACTION_CANCEL){aiming=false;invalidate();return true;}
      if(e.getAction()==MotionEvent.ACTION_UP && aiming){aiming=false;shoot(x,y);invalidate();return true;}
      return true;
    }
    void shoot(float tx,float ty){
      sound(sndShoot);
      float[] hit=trace(tx,ty,new Path()); float x=hit[0],y=hit[1];
      int br=-1,bc=-1; float best=Float.MAX_VALUE;
      for(int r=0;r<rows;r++)for(int col=0;col<cols;col++)if(grid[r][col]<0&&attachable(r,col)){float ex=bubbleX(r,col)-x,ey=bubbleY(r)-y,dd=ex*ex+ey*ey;if(dd<best){best=dd;br=r;bc=col;}}
      if(br<0)return;
      grid[br][bc]=current;
      int landedColor=colors[current];
      int popped=removeMatches(br,bc);
      if(popped>=3){score+=popped*10;combo++;sound(popped>=5?sndCombo:sndPop);vibrate(popped>=5?45:22);shake=Math.min(12,radius*.22f+popped);burst(x,y,landedColor,popped*5);removeFloating();message=(combo>1?"سلسلة رائعة! ":"رائع! ")+"+"+(popped*10);}
      else{combo=0;message="واصل التصويب";shots++;burst(x,y,landedColor,9);}
      current=next;next=random.nextInt(colors.length);
      if(shots>=9){shots=0;addRow();message="صف جديد!";}
      if(score>0 && score/600+1>level){level=score/600+1;message="مستوى جديد!";sound(sndLevel);vibrate(70);burst(getWidth()/2f,getHeight()*.35f,0xFFFFD36A,36);}
      saveBest();saveProgress();if(isBoardEmpty()){level++;resetBoard();sound(sndLevel);vibrate(80);message="أحسنت! انتقلت إلى المستوى "+level;saveProgress();}
      for(int col=0;col<cols;col++)if(grid[rows-1][col]>=0){gameOver=true;GameActivity.this.getPreferences(0).edit().putInt("score",0).putInt("level",1).apply();sound(sndOver);vibrate(120);break;}
    }
    void usePower(float tx,float ty){int br=-1,bc=-1;float best=Float.MAX_VALUE;for(int r=0;r<rows;r++)for(int col=0;col<cols;col++)if(grid[r][col]>=0){float bx=bubbleX(r,col),by=bubbleY(r);float d=(bx-tx)*(bx-tx)+(by-ty)*(by-ty);if(d<best){best=d;br=r;bc=col;}}if(br<0){selectedPower=0;return;}int removed=0;int effectColor=colors[grid[br][bc]];if(selectedPower==1){bombCount--;for(int r=Math.max(0,br-1);r<=Math.min(rows-1,br+1);r++)for(int col=Math.max(0,bc-1);col<=Math.min(cols-1,bc+1);col++)if(grid[r][col]>=0){grid[r][col]=-1;removed++;}sound(sndCombo);vibrate(65);shake=radius*.8f;burst(tx,ty,0xFFFF9D35,34);message="انفجار القنبلة!";}else if(selectedPower==2){lightningCount--;for(int r=0;r<rows;r++)if(grid[r][bc]>=0){grid[r][bc]=-1;removed++;}sound(sndCombo);vibrate(55);shake=radius*.65f;for(int i=0;i<8;i++)burst(bubbleX(Math.min(i,rows-1),bc),bubbleY(Math.min(i,rows-1)),0xFF7CEBFF,5);message="ضربة صاعقة!";}else{rainbowCount--;int color=grid[br][bc];current=color;sound(sndSwap);message="تم اختيار لون الهدف؛ أطلق الفقاعة!";selectedPower=0;return;}selectedPower=0;score+=removed*15;removeFloating();if(removed>0&&isBoardEmpty()){level++;resetBoard();sound(sndLevel);message="مرحلة جديدة!";}saveBest();saveProgress();}
    float bubbleX(int r,int col){return boardLeft+cellX*(col+.5f+(((r+parity)&1)==1?.5f:0f));}
    float bubbleY(int r){return top+radius*1.9f+r*cellX*.866f;}
    boolean isBoardEmpty(){for(int[] row:grid)for(int v:row)if(v>=0)return false;return true;}
    void saveBest(){if(GameActivity.this.getPreferences(0).getInt("best",0)<score)GameActivity.this.getPreferences(0).edit().putInt("best",score).apply();}
    void saveProgress(){GameActivity.this.getPreferences(0).edit().putInt("level",level).putInt("score",score).apply();}
    int removeMatches(int sr,int sc){int color=grid[sr][sc];boolean[][] seen=new boolean[rows][cols];ArrayList<int[]> group=new ArrayList<>();ArrayDeque<int[]> q=new ArrayDeque<>();q.add(new int[]{sr,sc});seen[sr][sc]=true;while(!q.isEmpty()){int[] a=q.remove();group.add(a);for(int[] n:neighbors(a[0],a[1]))if(!seen[n[0]][n[1]]&&grid[n[0]][n[1]]==color){seen[n[0]][n[1]]=true;q.add(n);}}if(group.size()>=3){for(int[] a:group)grid[a[0]][a[1]]=-1;return group.size();}return 0;}
    void removeFloating(){boolean[][] seen=new boolean[rows][cols];ArrayDeque<int[]> q=new ArrayDeque<>();for(int c=0;c<cols;c++)if(grid[0][c]>=0){seen[0][c]=true;q.add(new int[]{0,c});}while(!q.isEmpty()){int[] a=q.remove();for(int[] n:neighbors(a[0],a[1]))if(!seen[n[0]][n[1]]&&grid[n[0]][n[1]]>=0){seen[n[0]][n[1]]=true;q.add(n);}}for(int r=0;r<rows;r++)for(int c=0;c<cols;c++)if(grid[r][c]>=0&&!seen[r][c]){grid[r][c]=-1;score+=5;}}
    void addRow(){parity^=1;for(int r=rows-1;r>0;r--)grid[r]=grid[r-1].clone();for(int c=0;c<cols;c++)grid[0][c]=random.nextInt(colors.length);}
  }
}
