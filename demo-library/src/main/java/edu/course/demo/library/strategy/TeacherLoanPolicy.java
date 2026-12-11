package edu.course.demo.library.strategy;

import edu.course.demo.library.model.PatronType;

public final class TeacherLoanPolicy implements LoanPolicy {
    @Override public PatronType patronType() { return PatronType.TEACHER; }
    @Override public int loanDays() { return 30; }
}
