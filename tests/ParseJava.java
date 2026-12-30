import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;
public class ParseJava {
 public static void main(String[] args) throws Exception {
  var compiler=ToolProvider.getSystemJavaCompiler();
  var dc=new DiagnosticCollector<JavaFileObject>();
  var files=new ArrayList<java.io.File>();
  try(var stream=Files.walk(Path.of(args[0]))) { stream.filter(p->p.toString().endsWith(".java")).forEach(p->files.add(p.toFile())); }
  try(var fm=compiler.getStandardFileManager(dc,null,null)){
   JavacTask task=(JavacTask)compiler.getTask(null,fm,dc,List.of("-proc:none","-source","17"),null,fm.getJavaFileObjectsFromFiles(files));
   task.parse();
   for(var d:dc.getDiagnostics()) if(d.getKind()==Diagnostic.Kind.ERROR) throw new IllegalStateException(d.toString());
   System.out.println("PASS Java 17 syntax: "+files.size()+" files");
  }
 }
}
