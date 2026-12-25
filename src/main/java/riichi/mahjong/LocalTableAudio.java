package riichi.mahjong;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.*;
import net.minecraft.server.packs.repository.*;
import net.minecraft.server.packs.resources.IoSupplier;
import net.neoforged.neoforge.event.AddPackFindersEvent;

/** Exposes only allow-listed local audio files to Minecraft's normal Ogg loader. */
final class LocalTableAudio extends PathPackResources {
    private final Map<String,Path> clips;
    private final byte[] definitions;

    private LocalTableAudio(PackLocationInfo info,Path root){
        super(info,root);
        var available=new LinkedHashMap<String,Path>();
        var sounds=new JsonObject();
        for(String key:TableAudioFiles.ALL){
            Path ogg=root.resolve(key+".ogg");
            if(!Files.isRegularFile(ogg,LinkOption.NOFOLLOW_LINKS))continue;
            available.put("sounds/table_local/"+key+".ogg",ogg);
            var entry=new JsonObject();
            entry.addProperty("name",Mahjong.ID+":table_local/"+key);
            entry.addProperty("attenuation_distance",TableAudioFiles.RANGE);
            if(TableAudioFiles.BGM.equals(key))entry.addProperty("stream",true);
            var list=new JsonArray();list.add(entry);
            var event=new JsonObject();event.addProperty("replace",true);event.add("sounds",list);
            sounds.add("table_local/"+key,event);
        }
        clips=Map.copyOf(available);
        definitions=sounds.toString().getBytes(StandardCharsets.UTF_8);
    }
    static void register(AddPackFindersEvent event){
        if(event.getPackType()!=PackType.CLIENT_RESOURCES)return;
        event.addRepositorySource(out->{
            var info=new PackLocationInfo("maid_riichi_local_audio",Component.literal("Riichi Local Audio"),PackSource.BUILT_IN,Optional.empty());
            var pack=Pack.readMetaAndCreate(info,BuiltInPackSource.fromName(location->new LocalTableAudio(location,TableAudioFiles.root())),
                PackType.CLIENT_RESOURCES,new PackSelectionConfig(true,Pack.Position.TOP,true));
            if(pack!=null)out.accept(pack);
        });
    }
    @Override public IoSupplier<InputStream> getRootResource(String... segments){
        if(segments.length!=1||!segments[0].equals("pack.mcmeta"))return null;
        int format=SharedConstants.getCurrentVersion().getPackVersion(PackType.CLIENT_RESOURCES);
        byte[] metadata=("{\"pack\":{\"description\":\"Local Riichi audio\",\"pack_format\":"+format+"}}").getBytes(StandardCharsets.UTF_8);
        return ()->new ByteArrayInputStream(metadata);
    }
    @Override public Set<String> getNamespaces(PackType type){
        return type==PackType.CLIENT_RESOURCES&&!clips.isEmpty()?Set.of(Mahjong.ID):Set.of();
    }
    @Override public IoSupplier<InputStream> getResource(PackType type,ResourceLocation id){
        if(type!=PackType.CLIENT_RESOURCES||!id.getNamespace().equals(Mahjong.ID))return null;
        if(id.getPath().equals("sounds.json")&&!clips.isEmpty())return ()->new ByteArrayInputStream(definitions);
        Path file=clips.get(id.getPath());
        return file==null?null:()->Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS);
    }
    @Override public void listResources(PackType type,String namespace,String path,ResourceOutput out){
        if(type!=PackType.CLIENT_RESOURCES||!namespace.equals(Mahjong.ID))return;
        clips.forEach((resource,file)->{
            if(path.isEmpty()||resource.startsWith(path+"/"))out.accept(Mahjong.id(resource),()->Files.newInputStream(file,LinkOption.NOFOLLOW_LINKS));
        });
    }
}
