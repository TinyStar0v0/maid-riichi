package riichi.mahjong.rules;

/** The physical slots align with the rendered sides, not the order players join. */
public final class SeatLayout {
    private SeatLayout() {}
    public static int x(int side){return side==1?1:side==3?-1:0;}
    public static int z(int side){return side==0?1:side==2?-1:0;}
    public static int seat(int dx,int dz,int seats){
        for(int i=0;i<seats;i++){
            int side=BoardGeometry.side(i,seats);
            if(dx==2*x(side)&&dz==2*z(side))return i;
        }
        return -1;
    }
    public static int facingSide(double x,double z){return Math.abs(x)>Math.abs(z)?(x>0?1:3):(z>=0?0:2);}
    public static boolean isNorthSide(int side){return side==2;}
    public static boolean hasSide(int side,int seats){return side>=0&&side<4&&(seats!=3||!isNorthSide(side));}
    public static int joinSlot(double x,double z,int seats,int occupied){
        return hasSide(facingSide(x,z),seats)?nearestFree(x,z,seats,occupied):-1;
    }
    public static int nearestFree(double x,double z,int seats,int occupied){
        int best=-1;double score=Double.NEGATIVE_INFINITY;
        for(int i=0;i<seats;i++)if((occupied&(1<<i))==0){
            int side=BoardGeometry.side(i,seats);double a=x*x(side)+z*z(side);
            if(a>score){score=a;best=i;}
        }
        return best;
    }
}
