---
name: room-migration
description: "Room 3 schema and data migrations for the Runatal app. Use to add or change a table, column, index, entity or DAO, to increase the database version, and to repair stored data."
---

# Room Migration

The project uses Room 3. All Room imports are `androidx.room3.*`, not `androidx.room.*`. Migrations use `SQLiteConnection`, not `SupportSQLiteDatabase`.

## Checklist

`N` is the current version, and `M` is `N + 1`. Read the current version in the `@Database` annotation in `RunatalDatabase.kt`.

1. Create or change the entity in `data/local/entity/`.
2. For a new table, add a DAO in `data/local/dao/`, add the entity to `@Database(entities = [...])`, add an abstract DAO function to `RunatalDatabase`, and provide the DAO in `DatabaseModule`.
3. Declare `MIGRATION_N_M` in the `RunatalDatabase` companion. Put schema-only SQL there. Put logic that changes data in an object in `data/local/migration/`, and call its `migrate(connection)`.
4. Increase `version` in `@Database`.
5. Add the migration to `addMigrations(...)` in `DatabaseModule`. Room does not find it by itself.
6. Export the schema with `./gradlew kspDebugKotlin`, and commit the new JSON in `app/schemas/`.
7. Add a `MigrationTestHelper` case to `RunatalDatabaseMigrationTest` in `app/src/androidTest/.../data/local/`. If the migration changes data, also add a JVM `*MigrationTest` in `app/src/test/.../data/local/`.
8. Run the JVM migration tests. The CI emulator job runs the instrumented test.

The work is complete when the exported schema agrees with the entities, and a test migrates from version `N` with existing rows and checks those rows.

## File locations

Paths are relative to `app/src/main/java/com/po4yka/runatal/`.

| What | Path |
|------|------|
| Database class, version, entity list | `data/local/RunatalDatabase.kt` |
| Entities | `data/local/entity/` |
| DAOs | `data/local/dao/` |
| Migrations that change data | `data/local/migration/` |
| Registration and DAO providers | `di/DatabaseModule.kt` |
| Exported schemas (from the repository root) | `app/schemas/` |

## Migration template

```kotlin
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL

val MIGRATION_N_M = object : Migration(N, M) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL("ALTER TABLE table_name ADD COLUMN colName INTEGER NOT NULL DEFAULT 0")
        connection.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_table_name_colName` ON `table_name` (`colName`)"
        )
    }
}
```

The SQL must give the same schema as the entity: names, types, nullability, defaults and indices. To compare, use the `createSql` values in the exported JSON.

## Entity template

```kotlin
import androidx.room3.Entity
import androidx.room3.Index
import androidx.room3.PrimaryKey

/** Brief description of the row. */
@Entity(
    tableName = "table_name",
    indices = [Index(value = ["name"])]
)
data class NewEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long = 0L
)
```

## DAO provider template

```kotlin
/** Provides the [NewEntityDao]. */
@Provides
@Singleton
fun provideNewEntityDao(database: RunatalDatabase): NewEntityDao = database.newEntityDao()
```

## Keep user data

Write an explicit migration for each version step. `fallbackToDestructiveMigration()` deletes the quotes of the user, so this project does not use it.

To change a column type or a constraint, make a new table, copy the rows, drop the old table and rename the new one.
