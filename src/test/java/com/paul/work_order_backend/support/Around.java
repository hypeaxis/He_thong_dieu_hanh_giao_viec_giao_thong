package com.paul.work_order_backend.support;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.concurrent.Callable;
import org.springframework.beans.factory.config.BeanPostProcessor;

/** Lets a test step in around the calls to one interface of the application, for example to make a write fail. */
public final class Around {

    public interface Advice {
        /** {@code real} performs the call; it sees changes made to {@code args}. */
        Object call(Method method, Object[] args, Callable<Object> real) throws Exception;
    }

    private Around() {
    }

    public static <T> BeanPostProcessor every(Class<T> type, Advice advice) {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (!type.isInstance(bean)) {
                    return bean;
                }
                return Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] {type},
                        (proxy, method, args) -> advice.call(method, args, () -> invoke(bean, method, args)));
            }
        };
    }

    private static Object invoke(Object bean, Method method, Object[] args) throws Exception {
        try {
            return method.invoke(bean, args);
        } catch (InvocationTargetException ex) {
            if (ex.getCause() instanceof Exception cause) {
                throw cause;
            }
            throw ex;
        }
    }
}
