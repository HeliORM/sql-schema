package com.heliorm.sql;

/** Column representing an integer number */
public non-sealed interface IntegerColumn extends Column {

    /**
     * Whether the column holds only non-negative values (MySQL/MariaDB {@code UNSIGNED}). A model that does not say
     * leaves it false. A column read from the database that is unsigned keeps the attribute when the verifier has to
     * modify it for some other reason, instead of silently turning it into a signed column.
     *
     * @return true if unsigned
     */
    default boolean unsigned() {
        return false;
    }
}
