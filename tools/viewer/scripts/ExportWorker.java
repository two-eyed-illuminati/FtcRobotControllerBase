import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.lang.reflect.InvocationTargetException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.tools.JavaCompiler;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;

// The watcher owns this JVM and replaces it when the planner or its dependencies change.
public final class ExportWorker {
  private static final String EXPORTER = "org.firstinspires.ftc.teamcode.auto.vis.ExportAutoPath";

  public static void main(String[] args) throws Exception {
    JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
    Path output = Path.of(args[0]);
    List<File> classpath = Arrays.stream(args[1].split(File.pathSeparator)).map(File::new).toList();
    URL[] dependencies = new URL[classpath.size() - 1];
    for (int i = 1; i < classpath.size(); i++) dependencies[i - 1] = classpath.get(i).toURI().toURL();
    URL[] project = {output.toUri().toURL(), classpath.get(0).toURI().toURL()};
    Map<String, String> routes = new HashMap<>();
    PrintStream replies = System.out;
    BufferedReader input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
    try (StandardJavaFileManager files = compiler.getStandardFileManager(null, null, StandardCharsets.UTF_8);
         URLClassLoader libraries = new URLClassLoader(dependencies, ClassLoader.getPlatformClassLoader())) {
      files.setLocation(javax.tools.StandardLocation.CLASS_PATH, classpath);
      List<String> options = List.of("-nowarn", "-proc:none", "-d", output.toString());
      for (String line; (line = input.readLine()) != null;) {
        String[] request = line.split("\t");
        ByteArrayOutputStream log = new ByteArrayOutputStream();
        PrintStream capture = new PrintStream(log, true, StandardCharsets.UTF_8);
        System.setOut(capture);
        System.setErr(capture);
        boolean ok = false;
        long started = System.nanoTime();
        // Reload project statics on each edit. Only compiler metadata, libraries and encoded paths survive.
        try (URLClassLoader loader = new URLClassLoader(project, libraries)) {
          var sources = files.getJavaFileObjectsFromStrings(Arrays.asList(request).subList(2, request.length));
          if (compiler.getTask(null, files, null, options, null, sources).call()) {
            long compiled = System.nanoTime();
            loader.loadClass(EXPORTER).getMethod("preview", String.class, File.class, Map.class)
              .invoke(null, request[0], new File(request[1]), routes);
            System.out.printf("Timings: compile %d ms, export %d ms%n",
              (compiled - started) / 1_000_000, (System.nanoTime() - compiled) / 1_000_000);
            ok = true;
          }
        } catch (InvocationTargetException error) {
          error.getCause().printStackTrace();
        } catch (Exception | LinkageError error) {
          error.printStackTrace();
        }
        replies.println((ok ? "OK " : "ERROR ") + Base64.getEncoder().encodeToString(log.toByteArray()));
        replies.flush();
      }
    }
  }
}
