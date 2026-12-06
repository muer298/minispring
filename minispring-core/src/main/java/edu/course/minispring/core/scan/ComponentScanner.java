package edu.course.minispring.core.scan;

import edu.course.minispring.core.ScopeType;
import edu.course.minispring.core.annotation.Component;
import edu.course.minispring.core.definition.BeanDefinition;
import edu.course.minispring.core.definition.BeanDefinitionRegistry;
import edu.course.minispring.core.exception.MiniSpringException;

import java.io.File;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;

/**
 * 进阶选做的限定扫描：只在普通编译输出目录递归查找 .class，
 * 识别类上直接标注的 @Component，生成 singleton 定义交给同一个注册表。
 * 不创建实例、不执行 @Init、不生成代理，也不扫描 JAR。
 */
public final class ComponentScanner {
    private final BeanDefinitionRegistry registry;

    public ComponentScanner(BeanDefinitionRegistry registry) {
        this.registry = registry;
    }

    public List<BeanDefinition> scan(String basePackage) {
        if (basePackage == null || basePackage.isBlank()) {
            throw new IllegalArgumentException("扫描包名不能为空");
        }
        String resourcePath = basePackage.replace('.', '/');
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        List<BeanDefinition> found = new ArrayList<>();
        try {
            Enumeration<URL> resources = loader.getResources(resourcePath);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                if (!"file".equals(url.getProtocol())) {
                    // 任务书限定：不要求扫描 JAR / 模块路径 / 自定义类加载器
                    continue;
                }
                Path root = Path.of(url.toURI());
                try (Stream<Path> paths = Files.walk(root)) {
                    paths.filter(path -> path.toString().endsWith(".class"))
                            .forEach(path -> inspect(root, path, basePackage, loader, found));
                }
            }
        } catch (Exception e) {
            throw new MiniSpringException("扫描包 " + basePackage + " 失败", e);
        }
        return found;
    }

    private void inspect(Path root, Path classFile, String basePackage,
                         ClassLoader loader, List<BeanDefinition> found) {
        String relative = root.relativize(classFile).toString()
                .replace(File.separatorChar, '.')
                .replaceFirst("\\.class$", "");
        String className = basePackage + "." + relative;
        if (className.contains("$")) {
            return; // 内部类不在本次范围内
        }
        try {
            Class<?> type = Class.forName(className, false, loader); // 不初始化、不实例化
            if (!type.isAnnotationPresent(Component.class)
                    || type.isInterface()
                    || Modifier.isAbstract(type.getModifiers())) {
                return;
            }
            String simpleName = type.getSimpleName();
            String beanName = Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
            found.add(new BeanDefinition(beanName, type, ScopeType.SINGLETON));
        } catch (ClassNotFoundException e) {
            throw new MiniSpringException("扫描到无法加载的类: " + className, e);
        }
    }

    /** 扫描结果统一走注册机制；重名同样明确报错。 */
    public void scanAndRegister(String basePackage) {
        for (BeanDefinition definition : scan(basePackage)) {
            registry.register(definition);
        }
    }
}
