package riichi.mahjong.rules;
import java.util.*;

public final class Tiles {
    private Tiles() {}
    public static int base(int t) { return t<34?t:4+9*(t-34); }
    public static boolean honor(int t) { return t>=27; }
    public static boolean edge(int t) { return honor(t)||t%9==0||t%9==8; }
    public static boolean allowed(int t,int seats) { return seats==4||t<1||t>7; }
    public static int dora(int tile,int seats) {
        int t=base(tile);
        if(t<27) return seats==3&&(t==0||t==8)?8-t:9*(t/9)+(t+1)%9;
        return t<31?27+(t-26)%4:31+(t-30)%3;
    }
    public static List<Integer> wall(int seats,int reds) {
        var a=new ArrayList<Integer>();
        for(int t=0;t<34;t++) if(allowed(t,seats)) for(int n=0;n<4;n++) a.add(t);
        for(int i=0;i<reds;i++) { int suit=(i+1)%3; a.set(a.indexOf(4+9*suit),34+suit); }
        return a;
    }
    public static final Comparator<Integer> ORDER=Comparator.<Integer>comparingInt(Tiles::base).thenComparingInt(Integer::intValue);
}
