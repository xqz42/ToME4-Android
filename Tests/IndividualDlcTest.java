package org.tome.mobilelab;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class IndividualDlcTest {
    static void check(boolean ok){if(!ok)throw new AssertionError();}
    static void verify(DlcPack pack,Set<String> expected)throws Exception{
        Map<String,File> sources=new HashMap<>();
        List<String> warnings=new ArrayList<>();
        String rows=pack.verifiedRows(sources,warnings);
        check(sources.keySet().equals(expected)&&warnings.isEmpty());
        for(String row:pack.rows.split("\n"))check(rows.contains(row)==expected.contains(row.split("\t")[2]));
    }
    public static void main(String[] args)throws Exception{
        File root=Files.createTempDirectory("individual-dlc").toFile();
        byte[] manifest=Files.readAllBytes(Paths.get("Android/res/raw/dlc.tsv"));
        DlcPack d=new DlcPack(root,new byte[0],manifest);
        Set<String> expected=new LinkedHashSet<>();
        try(ZipFile z=new ZipFile(args[0])){
            verify(d,expected);
            for(String row:d.rows.split("\n")){
                String path=row.split("\t")[2];
                try(DlcPack.Parts parts=d.new Parts();InputStream in=z.getInputStream(z.getEntry(path))){
                    check(parts.offer(in));parts.install(n->{});
                }
                expected.add(path);
                verify(new DlcPack(root,new byte[0],manifest),expected);
                System.out.println("Verified after restart: "+expected.size()+" "+path);
                if(expected.size()==1){
                    try(DlcPack.Parts parts=d.new Parts()){
                        check(!parts.offer(new ByteArrayInputStream(new byte[128])));
                        try{parts.install(n->{});throw new AssertionError();}catch(IOException ok){}
                    }
                    verify(d,expected);
                    try(DlcPack.Parts parts=d.new Parts();InputStream in=z.getInputStream(z.getEntry(path))){
                        check(parts.offer(in));parts.install(n->{});
                    }
                    verify(d,expected);
                }
            }
            try(InputStream in=new FileInputStream(args[0])){d.install(in,n->{});}
            verify(d,expected);
            System.out.println("Full ZIP, duplicate, invalid input and preservation OK");
        }finally{DlcPack.clear(root);}
    }
}
