package riichi.mahjong.rules;

/** Opening permissions. A north-side operator is a viewer, not a Mahjong seat. */
public final class TableLobby {
    private TableLobby() {}

    public enum Start { NONE, SEATED, NORTH_VIEWER }

    public record Readiness(boolean seatedStart,boolean maidStart) {
        public Start start(boolean seated,int side){
            if(seated)return seatedStart?Start.SEATED:Start.NONE;
            return maidStart&&SeatLayout.isNorthSide(side)?Start.NORTH_VIEWER:Start.NONE;
        }
    }

    public static Readiness assess(int seats,boolean fillBots,int occupied,int humans,int maids,boolean allPresent){
        if(!allPresent)return new Readiness(false,false);
        return new Readiness(humans>0&&(fillBots||occupied==seats),seats==3&&occupied==3&&maids==3);
    }
}
