package edu.course.minispring.core.definition;

import edu.course.minispring.core.exception.DuplicateBeanDefinitionException;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class DefaultBeanDefinitionRegistry implements BeanDefinitionRegistry {
    private final Map<String, BeanDefinition> definitions = new LinkedHashMap<>();

    @Override
    public void register(BeanDefinition definition) {
        if (definitions.containsKey(definition.name())) {
            throw new DuplicateBeanDefinitionException(definition.name());
        }
        definitions.put(definition.name(), definition);
    }

    @Override
    public Optional<BeanDefinition> findByName(String name) {
        return Optional.ofNullable(definitions.get(name));
    }

    @Override
    public List<BeanDefinition> findByType(Class<?> type) {
        return definitions.values().stream()
                .filter(def -> type.isAssignableFrom(def.beanClass()))
                .toList();
    }

    @Override
    public Collection<BeanDefinition> allDefinitions() {
        return List.copyOf(definitions.values());
    }
}
