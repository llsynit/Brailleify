import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.daisy.common.messaging.Message;
import org.daisy.pipeline.job.*;
import org.daisy.pipeline.script.*;
import com.versusoft.packages.ooo.odt2daisy.Odt2Daisy;

/** Proof of concept: ODT -> DTBook (odt2daisy) -> PEF (DAISY Pipeline dtbook-to-pef). */
public class OdtToPef {
  public static void main(String[] args) throws Exception {
    File odt = new File(args[0]).getAbsoluteFile();
    File outDir = new File(args[1]).getAbsoluteFile();
    Map<String,String> options = new LinkedHashMap<>();
    for (int i = 2; i + 1 < args.length; i += 2) options.put(args[i].replaceFirst("^--", ""), args[i + 1]);
    long t0 = System.currentTimeMillis();

    // 1. ODT -> DTBook, as in the bulktool's odt2daisy.java
    File work = Files.createTempDirectory("brailleify-poc").toFile();
    String name = odt.getName().replaceAll("\\.odt$", "");
    File dtbook = new File(work, name + ".xml");
    new File(work, "images").mkdirs();
    Odt2Daisy o2d = new Odt2Daisy(odt.getPath());
    o2d.init();
    o2d.setUidParam("no-uid");
    o2d.setWriteCSSParam(false);
    o2d.paginationProcessing();
    o2d.correctionProcessing();
    o2d.convertAsDTBook(dtbook.getPath(), "images");
    System.out.println("DTBook: " + dtbook + " valid=" + new Odt2Daisy(null).validateDTD(dtbook.getPath())
        + " (" + (System.currentTimeMillis() - t0) + " ms)");

    // 2. DTBook -> PEF with the Pipeline
    long t1 = System.currentTimeMillis();
    ScriptRegistry registry = ServiceLoader.load(ScriptRegistry.class).iterator().next();
    JobFactory jobFactory = ServiceLoader.load(JobFactory.class).iterator().next();
    BoundScript.Builder script = new BoundScript.Builder(registry.getScript("dtbook-to-pef").load())
        .withInput("source", dtbook)
        .withOption("include-pef", "true");
    for (Map.Entry<String,String> e : options.entrySet()) script.withOption(e.getKey(), e.getValue());
    System.out.println("Pipeline ready (" + (System.currentTimeMillis() - t1) + " ms)");
    try (Job job = jobFactory.newJob(script.build()).build().get()) {
      Thread runner = new Thread(job);
      runner.start();
      int last = -1;
      while (runner.isAlive()) {
        for (Message m : job.getMonitor().getMessageAccessor().createFilter().greaterThan(last).getMessages()) {
          if (m.getLevel() != Message.Level.DEBUG && m.getLevel() != Message.Level.TRACE)
            System.out.println("  [" + m.getLevel() + "] " + m.getText());
          last = Math.max(last, m.getSequence());
        }
        Thread.sleep(500);
      }
      System.out.println("Status: " + job.getStatus() + " (" + (System.currentTimeMillis() - t1) + " ms)");
      outDir.mkdirs();
      for (JobResult r : job.getResults().getResults("pef")) {
        File target = new File(outDir, new File(r.strip().getPath().getPath()).getName());
        try (InputStream in = r.read()) { Files.copy(in, target.toPath(), StandardCopyOption.REPLACE_EXISTING); }
        System.out.println("PEF: " + target + " (" + target.length() + " bytes)");
      }
      Files.copy(Paths.get(job.getLogFile()), new File(outDir, name + ".log").toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    System.exit(0);
  }
}
