package com.kakum.lodge.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * A stay must end after it starts. Checked on the whole request, because it compares two fields; the error is
 * reported against {@code checkOut}, so clients see it in the {@code fields} map like any other field error.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = CheckOutAfterCheckIn.Validator.class)
public @interface CheckOutAfterCheckIn {

    String message() default "must be after checkIn";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<CheckOutAfterCheckIn, BookCabinRequest> {

        @Override
        public boolean isValid(BookCabinRequest request, ConstraintValidatorContext context) {
            if (request.checkIn() == null || request.checkOut() == null) {
                return true; // @NotNull reports a missing date; there is nothing to compare.
            }
            if (request.checkOut().isAfter(request.checkIn())) {
                return true;
            }
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(context.getDefaultConstraintMessageTemplate())
                    .addPropertyNode("checkOut")
                    .addConstraintViolation();
            return false;
        }
    }
}
