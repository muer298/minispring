package edu.course.minispring.tests.scanned;

import edu.course.minispring.core.annotation.Component;
import edu.course.minispring.core.annotation.Init;

@Component
public final class ScannedService {
    public static int initCount;

    private final ScannedDependency dependency;

    public ScannedService(ScannedDependency dependency) {
        this.dependency = dependency;
    }

    @Init
    public void initialize() {
        initCount++;
    }

    public ScannedDependency dependency() {
        return dependency;
    }
}
