package edu.course.demo.library.strategy;

import edu.course.demo.library.model.PatronType;

/** 策略模式：借阅人类型决定借期。 */
public interface LoanPolicy {
    PatronType patronType();

    int loanDays();
}
