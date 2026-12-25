package riichi.mahjong.rules;

/** Coordinates are fractions of the travel available after accounting for the panel size. */
public final class HudPlacement {
    public static final int MIN_SIZE=50,MAX_SIZE=150,DEFAULT_SCORE_SIZE=80,DEFAULT_STATUS_SIZE=100;
    private HudPlacement(){}
    public static int sizePercent(int percent){return Math.clamp(percent,MIN_SIZE,MAX_SIZE);}
    public static float panelScale(int percent,int screenW,int screenH,int panelW,int panelH){
        float fit=Math.min(Math.max(1,screenW-4)/(float)panelW,Math.max(1,screenH-4)/(float)panelH);
        return Math.min(fit,Math.min(1f,fit)*sizePercent(percent)/100f);
    }
    public record Anchor(double x,double y){
        public Anchor{
            if(!Double.isFinite(x)||!Double.isFinite(y))throw new IllegalArgumentException("Non-finite HUD position");
            x=Math.clamp(x,0,1);y=Math.clamp(y,0,1);
        }
    }
    public record Bounds(int x,int y,int width,int height){
        public boolean contains(double mx,double my){return mx>=x&&mx<x+width&&my>=y&&my<y+height;}
    }
    public static Bounds place(Anchor anchor,int screenW,int screenH,int panelW,int panelH,int defaultX,int defaultY){
        int dx=Math.max(0,screenW-panelW),dy=Math.max(0,screenH-panelH);
        int x=anchor==null?Math.clamp(defaultX,0,dx):(int)Math.round(anchor.x*dx);
        int y=anchor==null?Math.clamp(defaultY,0,dy):(int)Math.round(anchor.y*dy);
        return new Bounds(x,y,panelW,panelH);
    }
    public static Anchor drag(Anchor previous,int screenW,int screenH,int panelW,int panelH,double x,double y){
        int dx=screenW-panelW,dy=screenH-panelH;
        return new Anchor(dx>0?x/dx:previous==null?0:previous.x,dy>0?y/dy:previous==null?0:previous.y);
    }
}
