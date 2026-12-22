import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import proguard.AppView;
import proguard.Configuration;
import proguard.ConfigurationParser;
import proguard.ProGuard;
import proguard.classfile.Clazz;
import proguard.classfile.VersionConstants;
import proguard.classfile.attribute.visitor.AllAttributeVisitor;
import proguard.classfile.visitor.AllMethodVisitor;
import proguard.classfile.visitor.ClassCleaner;
import proguard.classfile.visitor.ClassVersionFilter;
import proguard.classfile.visitor.ClassVisitor;
import proguard.pass.Pass;
import proguard.pass.PassRunner;
import proguard.preverify.CodePreverifier;
import proguard.preverify.Preverifier;

/**
 * Runs ProGuard with its single-threaded Preverifier parallelized across all CPU cores.
 * Preserves 100% identical shrinking and Java StackMapTable preverification.
 */
public class ParallelProGuard {
    public static void main(String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("Usage: ParallelProGuard <options>");
            System.exit(1);
        }

        Configuration configuration = new Configuration();
        try (ConfigurationParser parser = new ConfigurationParser(args, System.getProperties())) {
            parser.parse(configuration);
        }

        ProGuard proGuard = new ProGuard(configuration);
        Field passRunnerField = ProGuard.class.getDeclaredField("passRunner");
        passRunnerField.setAccessible(true);
        passRunnerField.set(proGuard, new ParallelPassRunner(configuration));
        proGuard.execute();
    }

    private static final class ParallelPassRunner extends PassRunner {
        private final Configuration configuration;

        ParallelPassRunner(Configuration configuration) {
            this.configuration = configuration;
        }

        @Override
        public void run(Pass pass, AppView appView) throws Exception {
            long startNs = System.nanoTime();
            if (pass instanceof Preverifier) {
                appView.programClassPool.classesAccept(new ClassCleaner());
                List<Clazz> classes = new ArrayList<>(appView.programClassPool.size());
                for (Clazz clazz : appView.programClassPool.classes()) {
                    classes.add(clazz);
                }

                int minVersion = configuration.microEdition
                    ? VersionConstants.CLASS_VERSION_1_5
                    : VersionConstants.CLASS_VERSION_1_6;
                boolean microEdition = configuration.microEdition;
                ThreadLocal<ClassVisitor> perThread = ThreadLocal.withInitial(() ->
                    new ClassVersionFilter(
                        minVersion,
                        new AllMethodVisitor(
                            new AllAttributeVisitor(
                                new CodePreverifier(microEdition)
                            )
                        )
                    )
                );

                ConcurrentLinkedQueue<String> slow = new ConcurrentLinkedQueue<>();
                classes.parallelStream().forEach(clazz -> {
                    long t0 = System.nanoTime();
                    clazz.accept(perThread.get());
                    long ms = (System.nanoTime() - t0) / 1_000_000L;
                    if (ms >= 500L) {
                        slow.add(String.format("%6dms %s", ms, clazz.getName()));
                    }
                });

                double secs = (System.nanoTime() - startNs) / 1_000_000_000.0;
                System.out.printf("ParallelProGuard: preverified %d classes in %.2fs%n", classes.size(), secs);
                if (!slow.isEmpty()) {
                    List<String> sortedSlow = new ArrayList<>(slow);
                    sortedSlow.sort(Comparator.reverseOrder());
                    System.out.println("ParallelProGuard: slowest classes:");
                    for (int i = 0; i < Math.min(10, sortedSlow.size()); i++) {
                        System.out.println("  " + sortedSlow.get(i));
                    }
                }
                return;
            }

            super.run(pass, appView);
            double secs = (System.nanoTime() - startNs) / 1_000_000_000.0;
            if (secs >= 1.0) {
                System.out.printf("ParallelProGuard: %s completed in %.2fs%n", pass.getClass().getSimpleName(), secs);
            }
        }
    }
}
