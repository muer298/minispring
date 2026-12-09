package edu.course.demo.library.strategy;

import edu.course.demo.library.model.PatronType;

public final class StudentLoanPolicy implements LoanPolicy {
    @Override public PatronType patronType() { return PatronType.STUDENT; }
    @Override public int loanDays() { return 14; }
}
