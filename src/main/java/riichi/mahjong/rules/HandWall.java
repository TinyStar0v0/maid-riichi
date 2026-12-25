package riichi.mahjong.rules;

import java.util.*;

/** Fixed at the start of one hand. Draws and kan replenishment only move cursors. */
final class HandWall {
    private final List<Integer> shuffled;
    private int low, high;

    HandWall(RuleSet rules,Random random){
        var tiles=Tiles.wall(rules.seats(),rules.reds());
        Collections.shuffle(tiles,random);
        shuffled=List.copyOf(tiles);
        high=shuffled.size()-14; // The last fourteen tiles form the original dead wall.
    }
    int liveCount(){return high-low;}
    int draw(){if(liveCount()==0)throw new NoSuchElementException();return shuffled.get(--high);}
    void replenish(){if(liveCount()==0)throw new NoSuchElementException();low++;}
    int dead(int slot){return shuffled.get(shuffled.size()-1-slot);}
}
