import java.nio.file.*;
import java.util.*;
import javax.tools.*;
import com.sun.source.util.JavacTask;

/** Syntax-only parse of Android source; does not require the SDK. Also runs plain Java math tests. */
class SourceCheck {
    public static void main(String[] args)throws Exception{
        JavaCompiler compiler=ToolProvider.getSystemJavaCompiler();
        if(compiler==null)throw new IllegalStateException("JDK compiler unavailable");
        Path root=Path.of("app/src/main/java");
        List<Path> sources;
        try(var walk=Files.walk(root)){sources=walk.filter(p->p.toString().endsWith(".java")).toList();}
        DiagnosticCollector<JavaFileObject> diagnostics=new DiagnosticCollector<>();
        try(StandardJavaFileManager fm=compiler.getStandardFileManager(diagnostics,null,null)){
            JavacTask task=(JavacTask)compiler.getTask(null,fm,diagnostics,List.of("-source","17","-target","17","-proc:none"),null,fm.getJavaFileObjectsFromPaths(sources));
            for(var ignored:task.parse()){}
            boolean error=false;
            for(var diag:diagnostics.getDiagnostics()){
                System.out.println(diag);
                if(diag.getKind()==Diagnostic.Kind.ERROR)error=true;
            }
            if(error)throw new AssertionError("Java source syntax check failed");
            System.out.println("PASS Java syntax parse ("+sources.size()+" files)");
        }
        Path output=Files.createTempDirectory("geo-math-");
        try{
            int code=compiler.run(null,null,null,"-source","17","-target","17","-d",output.toString(),
                "app/src/main/java/com/geo/countdown/SecondsMath.java","tests/SecondsMathTest.java",
                "app/src/main/java/com/geo/countdown/TaskPresentation.java","app/src/main/java/com/geo/countdown/SessionMath.java","tests/TaskPresentationTest.java");
            if(code!=0)throw new AssertionError("Math compilation failed");
            try(var loader=new java.net.URLClassLoader(new java.net.URL[]{output.toUri().toURL()})){
                loader.loadClass("com.geo.countdown.SecondsMathTest").getMethod("main",String[].class).invoke(null,(Object)new String[0]);
                loader.loadClass("com.geo.countdown.TaskPresentationTest").getMethod("main",String[].class).invoke(null,(Object)new String[0]);
            }
        }finally{
            try(var files=Files.walk(output)){for(Path p:files.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(p);}
        }
    }
}
