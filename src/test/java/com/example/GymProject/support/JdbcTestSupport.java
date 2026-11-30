package com.example.GymProject.support;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ParameterMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import javax.sql.DataSource;

import org.springframework.jdbc.core.simple.JdbcClient;

public final class JdbcTestSupport {

	private final ArrayDeque<Reply> replies = new ArrayDeque<>();
	private final List<Statement> statements = new ArrayList<>();
	private final JdbcClient client;

	public JdbcTestSupport() throws SQLException {
		DataSource source = mock(DataSource.class);
		Connection connection = mock(Connection.class);
		DatabaseMetaData database = mock(DatabaseMetaData.class);
		when(source.getConnection()).thenReturn(connection);
		when(connection.getMetaData()).thenReturn(database);
		when(database.getDatabaseProductName()).thenReturn("PostgreSQL");
		when(database.getDriverName()).thenReturn("PostgreSQL JDBC Driver");
		when(connection.prepareStatement(anyString())).thenAnswer(call -> {
			Reply reply = replies.removeFirst();
			Statement statement = new Statement(call.getArgument(0), new LinkedHashMap<>());
			statements.add(statement);
			return prepared(statement, reply, connection);
		});
		client = JdbcClient.create(source);
	}

	public JdbcClient client() {
		return client;
	}

	@SafeVarargs
	public final void query(Map<String, Object>... rows) {
		replies.addLast(new Reply(List.of(rows), 0));
	}

	public void update(int count) {
		replies.addLast(new Reply(List.of(), count));
	}

	public List<Statement> statements() {
		return List.copyOf(statements);
	}

	public static Map<String, Object> row(Object... pairs) {
		Map<String, Object> row = new LinkedHashMap<>();
		for (int i = 0; i < pairs.length; i += 2) {
			row.put((String) pairs[i], pairs[i + 1]);
		}
		return row;
	}

	private static PreparedStatement prepared(Statement statement, Reply reply, Connection connection)
			throws SQLException {
		ResultSet result = resultSet(reply.rows());
		ParameterMetaData parameters = mock(ParameterMetaData.class);
		return mock(PreparedStatement.class, call -> {
			String method = call.getMethod().getName();
			if (method.startsWith("set") && call.getArguments().length >= 2
					&& call.getArgument(0) instanceof Integer position) {
				Object value = method.equals("setNull") ? null : call.getArgument(1);
				statement.parameters().put(position, value);
			}
			return switch (method) {
				case "executeQuery" -> result;
				case "executeUpdate" -> reply.count();
				case "getParameterMetaData" -> parameters;
				case "getConnection" -> connection;
				default -> org.mockito.Answers.RETURNS_DEFAULTS.answer(call);
			};
		});
	}

	private static ResultSet resultSet(List<Map<String, Object>> rows) throws SQLException {
		var index = new AtomicInteger(-1);
		var lastValue = new AtomicReference<>();
		List<String> columns = rows.isEmpty() ? List.of() : List.copyOf(rows.getFirst().keySet());
		ResultSetMetaData metadata = mock(ResultSetMetaData.class);
		when(metadata.getColumnCount()).thenReturn(columns.size());
		when(metadata.getColumnLabel(org.mockito.ArgumentMatchers.anyInt()))
				.thenAnswer(call -> columns.get((int) call.getArgument(0) - 1));
		when(metadata.getColumnName(org.mockito.ArgumentMatchers.anyInt()))
				.thenAnswer(call -> columns.get((int) call.getArgument(0) - 1));
		return mock(ResultSet.class, call -> {
			String method = call.getMethod().getName();
			if (method.equals("next")) {
				return index.incrementAndGet() < rows.size();
			}
			if (method.equals("getMetaData")) {
				return metadata;
			}
			if (method.equals("findColumn")) {
				return column(columns, call.getArgument(0)) + 1;
			}
			if (method.equals("wasNull")) {
				return lastValue.get() == null;
			}
			if (method.startsWith("get") && call.getArguments().length > 0) {
				int position = column(columns, call.getArgument(0));
				Object value = rows.get(index.get()).get(columns.get(position));
				lastValue.set(value);
				return switch (method) {
					case "getString" -> value == null ? null : value.toString();
					case "getLong" -> value == null ? 0L : ((Number) value).longValue();
					case "getInt" -> value == null ? 0 : ((Number) value).intValue();
					case "getBoolean" -> value != null && (Boolean) value;
					case "getBigDecimal" -> (BigDecimal) value;
					case "getObject" -> value;
					default -> org.mockito.Answers.RETURNS_DEFAULTS.answer(call);
				};
			}
			return org.mockito.Answers.RETURNS_DEFAULTS.answer(call);
		});
	}

	private static int column(List<String> columns, Object key) throws SQLException {
		if (key instanceof Integer index) {
			return index - 1;
		}
		String name = key.toString().replace("_", "");
		for (int i = 0; i < columns.size(); i++) {
			if (columns.get(i).replace("_", "").equalsIgnoreCase(name)) {
				return i;
			}
		}
		throw new SQLException("Unknown column " + key);
	}

	public record Statement(String sql, Map<Integer, Object> parameters) {
	}

	private record Reply(List<Map<String, Object>> rows, int count) {
	}
}
