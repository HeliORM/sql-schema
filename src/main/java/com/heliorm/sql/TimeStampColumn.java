package com.heliorm.sql;

public non-sealed interface TimeStampColumn extends Column {

    /**
     * The number of digits kept for fractions of a second: 0 for whole seconds, 3 for milliseconds, up to 6 for
     * microseconds. MySQL and MariaDB create the column as {@code TIMESTAMP(precision)} and compare it when a table is
     * verified; the PostgreSQL modeller ignores it.
     *
     * @return The fractional-second precision, 0 by default
     */
    default int precision() {
        return 0;
    }
}
