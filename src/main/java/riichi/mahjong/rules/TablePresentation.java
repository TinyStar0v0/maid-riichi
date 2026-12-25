package riichi.mahjong.rules;

import java.util.*;
import static riichi.mahjong.rules.Scoring.*;

/** A public tabletop projection, not a second implementation of gameplay rules. */
public final class TablePresentation {
    private TablePresentation() {}
    public static final int BACK=-1;
    public static boolean reveal(int viewer,int seat,boolean privacy){return viewer==seat||viewer<0&&!privacy;}
    public static List<Integer> hand(Game game,int viewer,int seat,boolean privacy){
        return reveal(viewer,seat,privacy)?game.seat(seat).hand():List.of();
    }
    public static List<Integer> laidOutHand(Game game,int viewer,int seat,boolean privacy){
        var result=game.result();
        if(result==null||!result.exhaustive())return hand(game,viewer,seat,privacy);
        return result.reveals(seat)?game.seat(seat).hand():List.of();
    }
    /** Only a new, server-confirmed discard observed by an already subscribed client makes a sound. */
    public static boolean discardCue(boolean subscribed,boolean enabled,long previous,long current){
        return subscribed&&enabled&&current>previous;
    }
    public record SeatPoints(int wind,int points) {
        public boolean dealer(){return wind==0;}
    }
    public static int seatForWind(int wind,int dealer,int count){return Math.floorMod(dealer+wind,count);}
    /** HUD order starts at East and includes only the actual seats from the snapshot. */
    public static List<SeatPoints> scoreRows(int dealer,int[] points){
        int count=points.length;
        if((count!=3&&count!=4)||dealer<0||dealer>=count)return List.of();
        var rows=new ArrayList<SeatPoints>(count);
        for(int wind=0;wind<count;wind++)rows.add(new SeatPoints(wind,points[seatForWind(wind,dealer,count)]));
        return rows;
    }
    public record WallTile(int slot,int face,boolean dead) {}
    /** Physical slots in draw order, starting at the opening. The dead wall is read back from the other end. */
    public static List<WallTile> wall(int seats,int live,int used,List<Integer> indicators){
        int total=seats==3?108:136, boundary=total-14;
        var out=new ArrayList<WallTile>();
        for(int slot=boundary-used-live;slot<boundary-used;slot++)out.add(new WallTile(slot,BACK,false));
        for(int slot=boundary-used;slot<total;slot++){
            // The final two stacks, just across the opening, are the rinshan stacks.
            // Reverse stack order, not the top/bottom order within each stack.
            int deadId=((total-1-slot)/2)*2+slot%2;
            if(deadId<used)continue;
            int indicator=(deadId-4)/2;
            // Only original dead-wall tiles can be indicators, never the replenishing live-wall tiles.
            int face=slot>=boundary&&deadId>=4&&deadId%2==0&&indicator<indicators.size()?indicators.get(indicator):BACK;
            out.add(new WallTile(slot,face,true));
        }
        return out;
    }
    public record PlacedTile(int face,boolean sideways,boolean stacked) {}
    public static List<PlacedTile> meld(Meld meld,Game.Call origin,int seat,int seats){
        var tiles=new ArrayList<>(meld.tiles());var out=new ArrayList<PlacedTile>();
        if(meld.kind()==Kind.CLOSED_KAN){
            tiles.sort(Comparator.comparingInt(t->t>=34?0:1));
            return List.of(new PlacedTile(BACK,false,false),new PlacedTile(tiles.getFirst(),false,false),new PlacedTile(tiles.get(1),false,false),new PlacedTile(BACK,false,false));
        }
        int distance=Math.floorMod(origin.from()-seat,seats);
        tiles.remove(Integer.valueOf(origin.tile()));
        int extra=origin.added()?tiles.removeLast():BACK;
        // Next seat supplies from the right; opposite goes in the middle; previous goes on the left.
        int side=distance==seats-1?0:distance==1?tiles.size():1;
        for(int i=0;i<=tiles.size();i++){
            if(i==side){out.add(new PlacedTile(origin.tile(),true,false));if(origin.added())out.add(new PlacedTile(extra,true,true));}
            if(i<tiles.size())out.add(new PlacedTile(tiles.get(i),false,false));
        }
        return out;
    }
}
