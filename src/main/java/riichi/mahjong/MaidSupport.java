package riichi.mahjong;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.fml.ModList;

/** The common mod never resolves maid-specific classes unless the optional mod is loaded. */
final class MaidSupport {
    private MaidSupport() {}
    static boolean loaded(){return ModList.get().isLoaded("touhou_little_maid");}
    static void install(){if(loaded())BoardMaid.install();}
    static Entity createSeat(EntityType<?> type,Level level){
        // Always keep the old registry ID, including on installs without the optional mod.
        return loaded()?BoardMaid.createSeat(type,level):new StoolSeat(type,level);
    }
    static boolean isNativeSeat(Entity e){return loaded()&&BoardMaid.isNativeSeat(e);}
    static boolean hasRider(ServerLevel l,UUID seat,UUID maid){return loaded()&&BoardMaid.hasRider(l,seat,maid);}
    static void releaseMount(ServerLevel l,UUID seat){if(loaded())BoardMaid.releaseMount(l,seat);}
}
