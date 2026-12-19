package cn.zaink.mock3.conf;

import cn.zaink.mock3.conf.interceptor.AuthorizeInterceptor;
import cn.zaink.mock3.conf.interceptor.CostTimeHandlerInterceptor;
import cn.zaink.mock3.core.filter.MockFilter;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.boot.web.servlet.ServletComponentScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * @author zaink
 **/
@Slf4j
@ServletComponentScan("cn.zaink.mock3")
@Configuration
public class WebConfiguration implements WebMvcConfigurer {

    private final AuthorizeInterceptor authorizeInterceptor;

    public WebConfiguration(AuthorizeInterceptor authorizeInterceptor) {
        this.authorizeInterceptor = authorizeInterceptor;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOrigins("*")
                .allowedMethods("*")
                .allowedHeaders("*");
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authorizeInterceptor)
                .addPathPatterns("/system/**", "/user/**", "/role/**", "/auth/logout");
        registry.addInterceptor(new CostTimeHandlerInterceptor());
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/").setViewName("forward:/index.html");
    }

    @Bean
    public FilterRegistrationBean<MockFilter> mockFilterRegistration(MockFilter mockFilter) {
        FilterRegistrationBean<MockFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(mockFilter);
        registration.addUrlPatterns("/mock/*", "/fake/*");
        registration.setName("MockFilter");
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }
}
