package com.heliorm.sql;

import java.util.OptionalInt;
import java.util.Set;

/** Abstraction representing a SQL table index
 *
 */
public interface Index {

    /** Get the name of the index
     *
     * @return The name
     */
    String name();

    /** Get the table to which the index applies
     *
     * @return The table
     */
    Table table();

    /** Get the columns in the table making up the index.
     *
     * @return The columns
     */
    Set<Column> columns();

    /** Is the index unique?
     *
     * @return True if so
     */
    boolean unique();

    /** The number of leading characters (or bytes, for binary columns) of the given column that the index covers,
     * for a prefix index such as MySQL's {@code KEY name (username(32))}.
     *
     * <p>Empty, the default, means the whole column is indexed.
     *
     * @param column One of the columns in {@link #columns()}
     * @return The prefix length, if the column is only partly indexed
     */
    default OptionalInt prefixLength(Column column) {
        return OptionalInt.empty();
    }

}
