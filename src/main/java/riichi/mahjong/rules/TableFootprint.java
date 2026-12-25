package riichi.mahjong.rules;

public final class TableFootprint {
    private TableFootprint() {}
    public static final int CORE=5;
    public static final int LEG_TOP=13, SKIRT_TOP=15, TABLE_TOP=17;
    public static final double TABLE_HEIGHT=TABLE_TOP/16.0;
    public static final double STOOL_HEIGHT=15/16.0;
    public static final double PLAY_HEIGHT=TABLE_HEIGHT+.002;
    public static int part(int dx,int dz){return 5+dx+3*dz;}
    public static int x(int part){return (part-1)%3-1;}
    public static int z(int part){return (part-1)/3-1;}
}
