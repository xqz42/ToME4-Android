package org.tome.mobilelab;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;

public class CatalogTest {
    static DlcPack parse(String s) throws IOException {
        return new DlcPack(new File("."),new byte[0],s.getBytes(StandardCharsets.UTF_8));
    }
    public static void main(String[] args) throws Exception {
        String text=new String(Files.readAllBytes(Paths.get("Android/res/raw/dlc.tsv")),StandardCharsets.UTF_8).replace("\r\n","\n");
        DlcPack a=parse(text), b=parse(text.replace("\n","\r\n"));
        if(!a.rows.equals(b.rows)||!a.legacy.equals(b.legacy)||!a.folder.equals(b.folder))throw new AssertionError();
        for(String bad:new String[]{text.replace("@dlcs","@bad"),text.replace("game/dlcs/","../")}) {
            try{parse(bad);throw new AssertionError();}catch(IOException expected){}
        }
        System.out.println("LF / CRLF match, invalid header and path rejected");
    }
}
