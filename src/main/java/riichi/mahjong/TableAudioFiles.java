package riichi.mahjong;

import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.*;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import net.neoforged.fml.loading.FMLPaths;
import riichi.mahjong.rules.TableVoice;

/** Optional, local audio. No audio is bundled, copied across the network or fetched. */
final class TableAudioFiles {
    static final List<String> VOICE=Arrays.stream(TableVoice.values()).map(TableVoice::key).toList();
    static final String BGM="bgm";
    static final List<String> ALL=Stream.concat(VOICE.stream(),Stream.of(BGM)).toList();
    static final int RANGE=8, RANGE_SQUARED=RANGE*RANGE;
    private TableAudioFiles(){}
    static Path root(){return FMLPaths.CONFIGDIR.get().resolve(Mahjong.ID);}
    static void prepare(){
        Path folder=root();
        try{
            Files.createDirectories(folder);
            Files.writeString(folder.resolve("voice-files.txt"),"""
                在运行游戏的电脑上把自己的 Ogg Vorbis 文件放在本目录，然后重启客户端。
                riichi.ogg 立直 / double_riichi.ogg 两立直（只播这一条）
                chi.ogg 吃 / pon.ogg 碰 / kan.ogg 杠 / kita.ogg 拔北（三麻）
                ron.ogg 荣和 / tsumo.ogg 自摸 / bgm.ogg 对局音乐
                建议使用单声道；音量分别用「方块」和「唱片机/音符盒」调节。缺少哪个文件，哪个就静音。
                联机不会同步音频；每个人各自在自己的客户端放入音频。专用服务器不读取或上传这些音频。

                Place your own mono Ogg Vorbis files here and restart the client.
                riichi.ogg, double_riichi.ogg, chi.ogg, pon.ogg, kan.ogg, kita.ogg, ron.ogg, tsumo.ogg
                bgm.ogg is optional match music.
                Missing files are silent. Multiplayer never sends or downloads these files.
                """,StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
        }catch(FileAlreadyExistsException ignored){}
        catch(IOException|SecurityException e){LogUtils.getLogger().warn("Could not prepare local Riichi audio settings",e);}
    }
}
