import java.io.File;
import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;
public class ParseJava {
    public static void main(String[] args)throws Exception{
        JavaCompiler c=ToolProvider.getSystemJavaCompiler();DiagnosticCollector<JavaFileObject> errors=new DiagnosticCollector<>();
        try(StandardJavaFileManager fm=c.getStandardFileManager(errors,null,null)){
            JavacTask task=(JavacTask)c.getTask(null,fm,errors,List.of("-source","17","-proc:none"),null,fm.getJavaFileObjectsFromStrings(Arrays.asList(args)));
            int count=0;for(var unit:task.parse())count++;
            for(var e:errors.getDiagnostics())if(e.getKind()==Diagnostic.Kind.ERROR)throw new IllegalStateException(e.toString());
            System.out.println("PASS Java 17 syntax parsing: "+count+" application source files");
        }
    }
}
