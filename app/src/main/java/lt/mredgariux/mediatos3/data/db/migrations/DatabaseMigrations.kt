package lt.mredgariux.mediatos3.data.db.migrations

import androidx.room.migration.Migration

/**
 * Registry for explicit, forward-only schema migrations. Schema version 1 is the initial schema,
 * so no migration is required yet. Production database construction never enables destructive fallback.
 */
object DatabaseMigrations {
    val all: Array<Migration> = emptyArray()
}
