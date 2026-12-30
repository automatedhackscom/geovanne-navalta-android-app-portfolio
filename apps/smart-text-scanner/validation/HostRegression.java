import javax.tools.*;
import com.sun.source.util.JavacTask;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
import java.io.*;

/** Runs with java validation/HostRegression.java from project root (JDK 17+). */
public class HostRegression {
    public static void main(String[] args)throws Exception{
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        if(compiler==null)throw new IllegalStateException("JDK compiler unavailable");
        Path source=Path.of("app/src/main/java/com/geo/smarttextscanner"),out=Files.createTempDirectory("geo-regression-");
        try(StandardJavaFileManager fm=compiler.getStandardFileManager(null,null,java.nio.charset.StandardCharsets.UTF_8)){
            List<File> files;
            try(Stream<Path> walk=Files.walk(Path.of("app/src"))){files=walk.filter(p->p.toString().endsWith(".java")).map(Path::toFile).toList();}
            DiagnosticCollector<JavaFileObject> diag=new DiagnosticCollector<>();
            JavacTask task=(JavacTask)compiler.getTask(null,fm,diag,List.of("-proc:none","-source","17","-target","17"),null,fm.getJavaFileObjectsFromFiles(files));
            task.parse();
            for(Diagnostic<?> d:diag.getDiagnostics()){System.out.println(d);if(d.getKind()==Diagnostic.Kind.ERROR)throw new IllegalStateException("Java syntax failed");}
            System.out.println("PASS: parsed all "+files.size()+" Android and JUnit Java sources (syntax only)");
            List<String> modules=List.of("TextMerger","ScanLogic","EditorHistory","ExportFormats","QuadDetector");
            List<String> options=new ArrayList<>(List.of("-source","17","-target","17","-encoding","UTF-8","-d",out.toString()));
            for(String m:modules)options.add(source.resolve(m+".java").toString());
            options.add("validation/PureRegression.java");
            if(compiler.run(null,System.out,System.err,options.toArray(new String[0]))!=0)throw new AssertionError("Pure module compilation failed");
            String java=Path.of(System.getProperty("java.home"),"bin","java").toString();
            if(new ProcessBuilder(java,"-cp",out.toString(),"com.geo.smarttextscanner.PureRegression",out.toString()).inheritIO().start().waitFor()!=0)throw new AssertionError("Regression failed");
            // Copy test artifacts for independent verification, not production app contents.
            Files.copy(out.resolve("sample.docx"),Path.of("validation/sample.docx"),StandardCopyOption.REPLACE_EXISTING);
            Files.copy(out.resolve("sample.json"),Path.of("validation/sample.json"),StandardCopyOption.REPLACE_EXISTING);
            Files.copy(out.resolve("sample.csv"),Path.of("validation/sample.csv"),StandardCopyOption.REPLACE_EXISTING);
        }finally{try(Stream<Path> walk=Files.walk(out)){for(Path p:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}}
    }
}
