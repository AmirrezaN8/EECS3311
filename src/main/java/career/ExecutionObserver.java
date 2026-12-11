package career;

import java.util.function.Supplier;

/** Optional, thread-scoped observations for integrations that supply a trace exporter. */
final class ExecutionObserver {
    interface Observer {
        Call start(String operation, String name, Object arguments);
    }

    interface Call extends AutoCloseable {
        void succeeded(Object result);
        void failed(Exception error);
        @Override void close();
    }

    @FunctionalInterface interface Work<T, E extends Exception> { T run() throws E; }

    private static final ThreadLocal<Observer> CURRENT = new ThreadLocal<>();

    private ExecutionObserver() {}

    static void attach(Observer observer) { CURRENT.set(observer); }
    static void detach() { CURRENT.remove(); }

    static <T, E extends Exception> T tool(String name, Supplier<?> arguments, Work<T, E> work) throws E {
        return observe("execute_tool", name, arguments, work);
    }

    static <T, E extends Exception> T observe(String operation, String name, Supplier<?> arguments,
                                              Work<T, E> work) throws E {
        Observer observer = CURRENT.get();
        if (observer == null) return work.run();
        try (Call call = observer.start(operation, name, arguments.get())) {
            T result;
            try {
                result = work.run();
            } catch (Exception error) {
                call.failed(error);
                throw error;
            }
            call.succeeded(result);
            return result;
        }
    }
}
