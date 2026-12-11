package edu.course.demo.library.strategy;

import edu.course.demo.library.exception.LibraryBusinessException;
import edu.course.demo.library.model.PatronType;

import java.util.Map;

public final class LoanPolicyResolver {
    private final Map<PatronType, LoanPolicy> policies;

    public LoanPolicyResolver(StudentLoanPolicy student, TeacherLoanPolicy teacher) {
        policies = Map.of(student.patronType(), student, teacher.patronType(), teacher);
    }

    public LoanPolicy resolve(PatronType patronType) {
        LoanPolicy policy = policies.get(patronType);
        if (policy == null) {
            throw new LibraryBusinessException("没有对应借期策略: " + patronType);
        }
        return policy;
    }
}
