package org.tome.mobilelab;
import java.io.*;
import java.util.zip.*;
class CheckPack {
 public static void main(String[] args)throws Exception{
 File root=java.nio.file.Files.createTempDirectory("tome-pack-").toFile();
 try(ZipFile zip=new ZipFile("Output/ToME-ARM64.apk")){
 GamePack g=GamePack.read(root,zip);
 System.out.println(g.name);
 try(InputStream in=new FileInputStream("Output/Resources/"+g.name)){g.install(in,null);}
 try{g.install(new ByteArrayInputStream(new byte[16]),null);throw new AssertionError();}catch(IOException expected){}
 if(!new File(g.folder,"game/modules/tome-1.7.6.team").isFile())throw new AssertionError();
 System.out.println("verified full and rejected invalid ZIP");
 DlcPack.clear(root);
 }
 }
}
