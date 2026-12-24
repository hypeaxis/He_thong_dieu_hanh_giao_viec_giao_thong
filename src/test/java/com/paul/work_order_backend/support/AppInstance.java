package com.paul.work_order_backend.support;

import com.paul.work_order_backend.WorkOrderBackendApplication;
import java.util.HashMap;
import java.util.Map;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

/** The whole application, started and stopped by the test itself, on the same WO_IT, Redis DB 1 and wo-it as the other tests. */
public final class AppInstance implements AutoCloseable {

    private final ConfigurableApplicationContext context;

    private AppInstance(ConfigurableApplicationContext context) {
        this.context = context;
    }

    public static AppInstance start(Map<String, Object> overrides, BeanPostProcessor... fakes) {
        Map<String, Object> properties = new HashMap<>();
        BaseIntegrationIT.registerProperties((name, value) -> properties.put(name, value.get()));
        properties.put("spring.datasource.hikari.maximum-pool-size", 4);
        properties.putAll(overrides);
        return new AppInstance(new SpringApplicationBuilder(WorkOrderBackendApplication.class)
                .profiles("it")
                .registerShutdownHook(false)
                .initializers(ctx -> {
                    ctx.getEnvironment().getPropertySources().addFirst(new MapPropertySource("test", properties));
                    for (BeanPostProcessor fake : fakes) {
                        ctx.getBeanFactory().addBeanPostProcessor(fake);
                    }
                })
                .run());
    }

    public WoApi api() {
        return new WoApi(context.getEnvironment().getRequiredProperty("local.server.port", Integer.class), context);
    }

    public <T> T bean(Class<T> type) {
        return context.getBean(type);
    }

    @Override
    public void close() {
        context.close();
    }
}
