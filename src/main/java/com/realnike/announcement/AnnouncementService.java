package com.realnike.announcement;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.nio.file.*;
import java.io.*;
import java.time.LocalDate;
import java.util.Properties;
@Service
public class AnnouncementService {
 private final Path file;
 public AnnouncementService(@Value("${store.notice.path:./data/store-notice.properties}") String path){file=Path.of(path).toAbsolutePath().normalize();}
 public record Notice(String message, LocalDate startDate, LocalDate endDate, boolean enabled){}
 private LocalDate date(String s){return s==null||s.isBlank()?null:LocalDate.parse(s);}
 public synchronized Notice get(){if(!Files.exists(file))return new Notice("",null,null,false); Properties p=new Properties();try(var in=Files.newBufferedReader(file)){p.load(in);return new Notice(p.getProperty("message",""),date(p.getProperty("start")),date(p.getProperty("end")),Boolean.parseBoolean(p.getProperty("enabled")));}catch(IOException|RuntimeException e){throw new IllegalStateException("Không đọc được cấu hình thông báo",e);}}
 public String activeMessage(LocalDate today){try{Notice n=get();return n.enabled()&&(n.startDate()==null||!today.isBefore(n.startDate()))&&(n.endDate()==null||!today.isAfter(n.endDate()))?n.message():"";}catch(IllegalStateException e){return "";}}
 public synchronized void save(String message,LocalDate start,LocalDate end,boolean enabled){Properties p=new Properties();p.setProperty("message",message);p.setProperty("start",start==null?"":start.toString());p.setProperty("end",end==null?"":end.toString());p.setProperty("enabled",Boolean.toString(enabled));Path temp=null;try{Files.createDirectories(file.getParent());temp=Files.createTempFile(file.getParent(),"notice-",".tmp");try(var out=Files.newBufferedWriter(temp)){p.store(out,"RealNike store notice");}try{Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}catch(AtomicMoveNotSupportedException e){Files.move(temp,file,StandardCopyOption.REPLACE_EXISTING);}}catch(IOException e){throw new IllegalStateException("Không lưu được thông báo",e);}finally{if(temp!=null)try{Files.deleteIfExists(temp);}catch(IOException ignored){}}}
}
