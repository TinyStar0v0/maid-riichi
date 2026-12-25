package riichi.mahjong;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/** A single nearby music emitter; normal Minecraft sound settings and distance falloff apply. */
final class TableAudioClient {
    private static Track music;
    private static BlockPos source;
    private static int retry;
    private TableAudioClient(){}

    private static final class Track extends AbstractSoundInstance {
        Track(String key,BlockPos pos,boolean bgm){
            super(Mahjong.id("table_local/"+key),bgm?SoundSource.RECORDS:SoundSource.BLOCKS,RandomSource.create());
            x=pos.getX()+.5;y=pos.getY()+.5;z=pos.getZ()+.5;
            volume=bgm?.65f:1f;pitch=1;
            looping=bgm;attenuation=SoundInstance.Attenuation.LINEAR;
        }
    }
    static void cue(Wire.Cue cue){
        var mc=Minecraft.getInstance();
        if(mc.level==null||mc.player==null||!mc.player.isAlive()||!TableAudioFiles.VOICE.contains(cue.key())
            ||!mc.level.dimension().location().toString().equals(cue.dimension())
            ||mc.player.distanceToSqr(Vec3.atCenterOf(cue.pos()))>TableAudioFiles.RANGE_SQUARED)return;
        var sound=new Track(cue.key(),cue.pos(),false);
        if(mc.getSoundManager().getSoundEvent(sound.getLocation())!=null)mc.getSoundManager().play(sound);
    }
    static void reset(Minecraft mc){
        if(music!=null)mc.getSoundManager().stop(music);
        music=null;source=null;retry=0;
    }
    static void update(Minecraft mc,BlockPos target){
        if(!java.util.Objects.equals(source,target)){reset(mc);source=target;}
        if(target==null)return;
        var manager=mc.getSoundManager();
        if(music!=null&&manager.isActive(music))return;
        if(retry>0){retry--;return;}
        retry=20; // Also lets the track come back after sound reload or unmuting.
        var next=new Track(TableAudioFiles.BGM,target,true);
        if(manager.getSoundEvent(next.getLocation())!=null){music=next;manager.play(next);}
    }
}
