import com.kashif.myjlt.Parsers;
import com.kashif.myjlt.Parsers.Item;
import java.nio.file.*; import java.util.*;
public class T { public static void main(String[] a) throws Exception {
  long now = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm Z").parse("2026-11-02 23:40 +0400").getTime();
  String cal = new String(Files.readAllBytes(Paths.get("calendar.html")),"UTF-8");
  List<Item> all = Parsers.parseCalendar(cal, now);
  System.out.println("ALL "+all.size());
  for (Item i: all) System.out.println(String.format("%-24s|%-16s|%-9s|%s|%s|%s|%s|%s", i.title, Parsers.dateLabel(i), Parsers.relative(i,now), i.subtitle, i.time, i.venue, i.price, i.image));
  System.out.println("UPCOMING 5:"); for (Item i: Parsers.upcoming(all, now, 5)) System.out.println("  "+i.title+" | "+Parsers.dateLabel(i)+" | "+i.desc);
  List<Item> mv = Parsers.parseCinema(new String(Files.readAllBytes(Paths.get("cinema.html")),"UTF-8"), now, "https://jlt.ae/calendar/cinema-under-the-stars");
  System.out.println("MOVIES"); for (Item i: Parsers.upcoming(mv, now, 2)) System.out.println("  "+i.title+" | "+Parsers.dateLabel(i)+" | "+i.time+" | "+i.image);
  List<List<Item>> l = new ArrayList<>();
  l.add(Parsers.parseGoogleNews(new String(Files.readAllBytes(Paths.get("gnews.xml")),"UTF-8")));
  l.add(Parsers.parseBingNews(new String(Files.readAllBytes(Paths.get("bing.xml")),"UTF-8")));
  System.out.println("NEWS"); for (Item i: Parsers.topNews(l,5)) System.out.println("  "+i.title+" | "+i.subtitle+" | "+Parsers.ago(i.start,now)+" | "+i.link);
}}
