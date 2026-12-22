package org.tome.mobilelab;
import java.io.*;
import java.nio.file.Files;
class SourceCheck {
 public static void main(String[] args)throws Exception{
 File root=Files.createTempDirectory("source-check").toFile();
 try(InputStream idx=new FileInputStream("Build/app/resource-pack.tsv"); InputStream in=new FileInputStream(args[0])){
 GamePack g=new GamePack(root,idx);g.install(in,null);
 if(!new File(g.folder,"game/modules/tome-1.7.6.team").isFile())throw new AssertionError();
 System.out.println("source import OK");
 }finally{DlcPack.clear(root);}
 }
}
