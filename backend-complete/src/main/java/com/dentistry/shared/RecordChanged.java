package com.dentistry.shared;

import java.util.Map;

/**
 * Published by any module when it changes a record whose history matters (money, salary, stock, treatment).
 * The audit module listens; the publisher does not know that audit exists.
 *
 * @param before how the record looked, or null when it is new
 * @param after  how it looks now, or null when it was removed
 * @param about  says which one it was, and is kept even when it did not change (such as the month of a salary)
 */
public record RecordChanged(RecordType type, long recordId, long changedBy, Object before, Object after,
                            Map<String, Object> about) {

    public RecordChanged(RecordType type, long recordId, long changedBy, Object before, Object after) {
        this(type, recordId, changedBy, before, after, Map.of());
    }
}
