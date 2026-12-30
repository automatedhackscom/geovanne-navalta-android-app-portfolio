import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.util.*;
public class ParseJava {
 public static void main(String[] args) throws Exception {
  JavaCompiler c=ToolProvider.getSystemJavaCompiler();
  DiagnosticCollector<JavaFileObject> d=new DiagnosticCollector<>();
  try(StandardJavaFileManager fm=c.getStandardFileManager(d,null,null)){
   JavacTask task=(JavacTask)c.getTask(null,fm,d,List.of("-proc:none","-source","17","-target","17"),null,fm.getJavaFileObjectsFromStrings(Arrays.asList(args)));
   int count=0;for(var unit:task.parse()){count++;System.out.println("Parsed "+unit.getSourceFile().getName());}
   boolean error=false;for(var item:d.getDiagnostics()){System.out.println(item);if(item.getKind()==Diagnostic.Kind.ERROR)error=true;}
   if(error)System.exit(1);
   System.out.println("Java 17 syntax OK: "+count+" files");
  }
 }
}
