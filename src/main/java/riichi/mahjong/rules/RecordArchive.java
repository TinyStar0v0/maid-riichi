package riichi.mahjong.rules;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** A shared archive across the tables/worlds in one Minecraft game directory. */
public final class RecordArchive {
    public static final String DIRECTORY="riichi game record";
    private static final int KEEP=10;
    private static final Pattern FILENAME=Pattern.compile("riichi-[0-9]{19}\\.json");
    private RecordArchive(){}

    public static Path prepare(Path gameDir)throws IOException{
        Path folder=gameDir.resolve(DIRECTORY);
        Files.createDirectories(folder);
        if(!Files.isDirectory(folder,LinkOption.NOFOLLOW_LINKS))throw new IOException("Record archive is not a directory");
        return folder;
    }
    private static List<Path> records(Path folder)throws IOException{
        try(var paths=Files.list(folder)){
            return paths.filter(p->FILENAME.matcher(p.getFileName().toString()).matches()
                &&Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)).sorted(Comparator.reverseOrder()).toList();
        }
    }
    public static synchronized void write(Path gameDir,Instant completed,String json)throws IOException{
        Path folder=prepare(gameDir);
        var files=records(folder);
        long sequence=completed.toEpochMilli();
        if(!files.isEmpty()){
            long newest=Long.parseLong(files.getFirst().getFileName().toString().substring(7,26));
            if(newest==Long.MAX_VALUE)throw new IOException("Invalid record sequence");
            sequence=Math.max(sequence,newest+1);
        }
        Path target=folder.resolve(String.format(Locale.ROOT,"riichi-%019d.json",sequence));
        Path temporary=Files.createTempFile(folder,".riichi-",".tmp");
        try{
            Files.writeString(temporary,json,StandardCharsets.UTF_8);
            try{Files.move(temporary,target,StandardCopyOption.ATOMIC_MOVE);}
            catch(AtomicMoveNotSupportedException e){Files.move(temporary,target);}
        }finally{Files.deleteIfExists(temporary);}
        // Delete only mod-owned records, and only after the new record was successfully written.
        for(int i=KEEP-1;i<files.size();i++)Files.deleteIfExists(files.get(i));
    }
}
