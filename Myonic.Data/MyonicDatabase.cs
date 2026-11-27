using Myonic.Core.Models;
using Myonic.Data.Migrations;
using SQLite;

namespace Myonic.Data;

public sealed class MyonicDatabase : IAsyncDisposable
{
    private static readonly Type[] ModelTypes =
    [
        typeof(Exercise), typeof(TrainingProgram), typeof(ProgramWorkout),
        typeof(ProgramExercise), typeof(ScheduledWorkout), typeof(WorkoutSession),
        typeof(WorkoutExercise), typeof(SetEntry), typeof(PersonalRecord),
        typeof(BodyMeasurement), typeof(Goal)
    ];

    private readonly string _path;
    private readonly SemaphoreSlim _initLock = new(1, 1);
    private SQLiteAsyncConnection? _connection;
    private bool _disposed;

    public MyonicDatabase(string databasePath) => _path = databasePath;

    public string DatabasePath => _path;

    /// <summary>Открывает базу при первом обращении и применяет единый механизм миграций.</summary>
    public async Task<SQLiteAsyncConnection> GetConnectionAsync()
    {
        if (_connection is not null) return _connection;

        await _initLock.WaitAsync();
        try
        {
            if (_connection is not null) return _connection;

            // false = даты хранятся читаемым текстом, а не тиками
            var connection = new SQLiteAsyncConnection(_path, storeDateTimeAsTicks: false);
            await ApplyPragmasAsync(connection);

            // Единый механизм миграций: создание и версионирование всех таблиц схемы
            await Migrator.MigrateAsync(connection);

            // Всегда регистрируем сопоставление моделей sqlite-net (ImplicitPK | AutoIncPK),
            // иначе при повторных запусках (когда миграции уже применены) Insert/Find/Update/Delete
            // падают из-за отсутствия PK и пытаются вставлять Id = 0
            await InitializeMappingsAndHealAsync(connection);

            _connection = connection;
            return connection;
        }
        finally
        {
            _initLock.Release();
        }
    }

    /// <summary>
    /// Создает атомарную резервную копию базы данных без блокировки и риска повреждения данных.
    /// </summary>
    public async Task BackupAsync(string destinationPath)
    {
        var conn = await GetConnectionAsync();
        var dir = Path.GetDirectoryName(destinationPath);
        if (!string.IsNullOrWhiteSpace(dir))
        {
            Directory.CreateDirectory(dir);
        }

        var tempPath = destinationPath + $".{Guid.NewGuid():N}.tmp";
        try
        {
            await conn.ExecuteAsync("VACUUM INTO ?", tempPath);
            File.Move(tempPath, destinationPath, overwrite: true);
        }
        catch
        {
            if (File.Exists(tempPath))
            {
                try { File.Delete(tempPath); } catch { }
            }
            throw;
        }
    }

    public async Task ReplaceDatabaseFileAsync(string validatedBackupPath)
    {
        await _initLock.WaitAsync();
        try
        {
            if (_connection is not null)
            {
                await _connection.CloseAsync();
                _connection = null;
            }

            var rollbackPath = _path + $".prerestore.{Guid.NewGuid():N}.bak";
            bool hadExisting = File.Exists(_path);
            if (hadExisting)
            {
                File.Copy(_path, rollbackPath, overwrite: true);
            }

            try
            {
                DeleteWalSidecars(_path);
                File.Copy(validatedBackupPath, _path, overwrite: true);
                DeleteWalSidecars(_path);

                var connection = new SQLiteAsyncConnection(_path, storeDateTimeAsTicks: false);
                await ApplyPragmasAsync(connection);

                await Migrator.MigrateAsync(connection);
                await InitializeMappingsAndHealAsync(connection);

                var integrity = await connection.ExecuteScalarAsync<string>("PRAGMA integrity_check");
                if (!string.Equals(integrity, "ok", StringComparison.OrdinalIgnoreCase))
                {
                    await connection.CloseAsync();
                    throw new InvalidDataException($"Восстановленная база данных повреждена: {integrity}");
                }

                _connection = connection;
            }
            catch
            {
                if (hadExisting && File.Exists(rollbackPath))
                {
                    try
                    {
                        DeleteWalSidecars(_path);
                        File.Copy(rollbackPath, _path, overwrite: true);
                    }
                    catch
                    {
                    }
                }
                throw;
            }
            finally
            {
                if (File.Exists(rollbackPath))
                {
                    try { File.Delete(rollbackPath); } catch { }
                }
            }
        }
        finally
        {
            _initLock.Release();
        }
    }

    private static void DeleteWalSidecars(string dbPath)
    {
        var walPath = dbPath + "-wal";
        var shmPath = dbPath + "-shm";
        if (File.Exists(walPath))
        {
            try { File.Delete(walPath); } catch { }
        }
        if (File.Exists(shmPath))
        {
            try { File.Delete(shmPath); } catch { }
        }
    }

    private static async Task InitializeMappingsAndHealAsync(SQLiteAsyncConnection connection)
    {
        foreach (var type in ModelTypes)
        {
            await connection.CreateTableAsync(type, CreateFlags.ImplicitPK | CreateFlags.AutoIncPK);
        }

        // Очистка/восстановление некорректных строк с Id = 0, которые могли появиться без AutoIncPK
        await connection.RunInTransactionAsync(conn =>
        {
            conn.Execute("""
                DELETE FROM PersonalRecord
                WHERE SetEntryId IN (
                    SELECT se.Id FROM SetEntry se
                    INNER JOIN WorkoutExercise we ON we.Id = se.WorkoutExerciseId
                    INNER JOIN WorkoutSession ws ON ws.Id = we.WorkoutSessionId
                    WHERE ws.Id = 0 AND ws.FinishedAt IS NULL
                )
                """);
            conn.Execute("DELETE FROM WorkoutSession WHERE Id = 0 AND FinishedAt IS NULL");

            var zeroProgramExerciseCount = conn.ExecuteScalar<int>("SELECT COUNT(*) FROM ProgramExercise WHERE Id = 0");
            if (zeroProgramExerciseCount > 0)
            {
                conn.Execute("UPDATE ProgramExercise SET Id = (SELECT COALESCE(MAX(Id), 0) + 1 FROM ProgramExercise) WHERE Id = 0");
            }
        });
    }

    private static async Task ApplyPragmasAsync(SQLiteAsyncConnection connection)
    {
        await connection.ExecuteAsync("PRAGMA foreign_keys = ON");
        await connection.ExecuteScalarAsync<int>("PRAGMA busy_timeout = 5000");
        await connection.ExecuteScalarAsync<string>("PRAGMA journal_mode = WAL");
        await connection.ExecuteAsync("PRAGMA synchronous = NORMAL");
        await connection.ExecuteAsync("PRAGMA temp_store = MEMORY");
        await connection.ExecuteAsync("PRAGMA cache_size = -64000");
    }

    public async Task CloseConnectionAsync()
    {
        await _initLock.WaitAsync();
        try
        {
            if (_connection is not null)
            {
                await _connection.CloseAsync();
                _connection = null;
            }
        }
        finally
        {
            _initLock.Release();
        }
    }

    public async ValueTask DisposeAsync()
    {
        if (_disposed) return;

        await _initLock.WaitAsync();
        try
        {
            if (_disposed) return;
            _disposed = true;

            if (_connection is not null)
            {
                await _connection.CloseAsync();
                _connection = null;
            }
        }
        finally
        {
            _initLock.Release();
            _initLock.Dispose();
        }
    }
}
