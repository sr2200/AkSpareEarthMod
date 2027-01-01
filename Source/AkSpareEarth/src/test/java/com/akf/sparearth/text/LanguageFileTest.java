package com.akf.sparearth.text;

import com.akf.sparearth.ModConstants;
import com.akf.sparearth.config.SpareEarthConfig;
import com.akf.sparearth.data.WorldStatus;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 言語ファイル（ja_jp.json・en_us.json）とコードの文言がそろっているか（CLAUDE.md・詳細設計 12.2）。
 * - 2 つの言語ファイルのキーが同じ
 * - コードで使う翻訳キーがすべて言語ファイルにある（欠けると日本語のクライアントでも英語が出る）
 * - ja_jp.json の文がコードの日本語（フォールバック）と同じ
 * - 言語ファイルに、コードで使っていないキーが残っていない
 */
class LanguageFileTest {
	private static final String MESSAGE_PREFIX = "message." + ModConstants.MOD_ID + ".";
	private static final String CONFIG_PREFIX = "config." + ModConstants.MOD_ID + ".";
	/** 設定画面のソース（client のソースセット）。テストは Gradle のプロジェクトのフォルダで動く。 */
	private static final Path CONFIG_SCREEN = Path.of("src/client/java/com/akf/sparearth/client/config/SpareEarthConfigScreen.java");

	private static Map<String, String> ja;
	private static Map<String, String> en;

	@BeforeAll
	static void load() throws IOException {
		ja = readLang("ja_jp");
		en = readLang("en_us");
	}

	private static Map<String, String> readLang(String code) throws IOException {
		String path = "/assets/" + ModConstants.MOD_ID + "/lang/" + code + ".json";
		try (InputStream in = LanguageFileTest.class.getResourceAsStream(path)) {
			assertNotNull(in, "言語ファイルが無い: " + path);
			JsonObject json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
			Map<String, String> map = new TreeMap<>();
			json.entrySet().forEach(e -> map.put(e.getKey(), e.getValue().getAsString()));
			return map;
		}
	}

	@Test
	void sameKeysInBothLanguages() {
		Set<String> onlyJa = new TreeSet<>(ja.keySet());
		onlyJa.removeAll(en.keySet());
		Set<String> onlyEn = new TreeSet<>(en.keySet());
		onlyEn.removeAll(ja.keySet());
		assertTrue(onlyJa.isEmpty(), "en_us.json に無いキー: " + onlyJa);
		assertTrue(onlyEn.isEmpty(), "ja_jp.json に無いキー: " + onlyEn);
	}

	@Test
	void noEmptyValues() {
		ja.forEach((k, v) -> assertFalse(v.isBlank(), "ja_jp.json の空の文: " + k));
		en.forEach((k, v) -> assertFalse(v.isBlank(), "en_us.json の空の文: " + k));
	}

	@Test
	void placeholdersMatch() {
		for (String key : ja.keySet()) {
			if (en.containsKey(key)) {
				assertEquals(countPlaceholders(ja.get(key)), countPlaceholders(en.get(key)), "%s の数が言語で違う: " + key);
			}
		}
	}

	private static int countPlaceholders(String text) {
		Matcher m = Pattern.compile("%(\\d+\\$)?s").matcher(text);
		int n = 0;
		while (m.find()) {
			n++;
		}
		return n;
	}

	// ---- メッセージ（Messages） ----

	@Test
	void messagesMatchLanguageFiles() throws Exception {
		Map<String, String> used = collectMessages();
		assertFalse(used.isEmpty());
		List<String> problems = new ArrayList<>();
		used.forEach((key, japanese) -> {
			if (!ja.containsKey(key)) {
				problems.add("ja_jp.json に無い: " + key);
			} else if (!ja.get(key).equals(japanese)) {
				problems.add("ja_jp.json とコードの日本語が違う: " + key + "\n  コード: " + japanese + "\n  言語ファイル: " + ja.get(key));
			}
			if (!en.containsKey(key)) {
				problems.add("en_us.json に無い: " + key);
			}
		});
		for (String key : ja.keySet()) {
			if (key.startsWith(MESSAGE_PREFIX) && !used.containsKey(key)) {
				problems.add("コードで使っていないキー: " + key);
			}
		}
		assertTrue(problems.isEmpty(), String.join("\n", problems));
	}

	/** Messages の public static メソッドを、引数の組み合わせを変えて全部呼び、出てきた翻訳キーと日本語を集める。 */
	private static Map<String, String> collectMessages() throws Exception {
		Map<String, String> found = new TreeMap<>();
		for (Method m : Messages.class.getDeclaredMethods()) {
			if (!Modifier.isStatic(m.getModifiers()) || !Modifier.isPublic(m.getModifiers())
					|| !Component.class.isAssignableFrom(m.getReturnType())) {
				continue;
			}
			for (Object[] args : argumentCombinations(m.getParameterTypes(), 0)) {
				collect((Component) m.invoke(null, args), found);
			}
		}
		return found;
	}

	private static List<Object[]> argumentCombinations(Class<?>[] types, int index) {
		List<Object[]> result = new ArrayList<>();
		if (index == types.length) {
			result.add(new Object[types.length]);
			return result;
		}
		for (Object candidate : candidates(types[index])) {
			for (Object[] rest : argumentCombinations(types, index + 1)) {
				rest[index] = candidate;
				result.add(rest);
			}
		}
		return result;
	}

	private static List<Object> candidates(Class<?> type) {
		if (type == int.class) {
			return List.of(0, 1, 60, 3600);
		}
		if (type == long.class) {
			return List.of(0L, 1L, 60L, 3600L);
		}
		if (type == String.class) {
			List<Object> list = new ArrayList<>(List.of("x"));
			for (WorldStatus s : WorldStatus.values()) {
				list.add(s.getSerializedName());
			}
			return list;
		}
		if (Component.class.isAssignableFrom(type)) {
			return List.of(Component.literal("x"));
		}
		if (type.isEnum()) {
			return List.of(type.getEnumConstants());
		}
		throw new AssertionError("テストが知らない引数の型: " + type);
	}

	private static void collect(Component component, Map<String, String> found) {
		if (component.getContents() instanceof TranslatableContents t && t.getKey().startsWith(MESSAGE_PREFIX)) {
			String previous = found.put(t.getKey(), t.getFallback());
			assertTrue(previous == null || previous.equals(t.getFallback()), "同じキーに違う日本語: " + t.getKey());
			for (Object arg : t.getArgs()) {
				if (arg instanceof Component c) {
					collect(c, found);
				}
			}
		}
		for (Component sibling : component.getSiblings()) {
			collect(sibling, found);
		}
	}

	// ---- 設定画面（SpareEarthConfigScreen。client のソースセットなので、ソースを読んで調べる） ----

	@Test
	void configScreenMatchesLanguageFiles() throws IOException {
		Map<String, String> used = collectConfigScreen(Files.readString(CONFIG_SCREEN, StandardCharsets.UTF_8));
		assertTrue(used.size() > 50, "設定画面の文言を読み取れていない: " + used.size());
		List<String> problems = new ArrayList<>();
		used.forEach((key, japanese) -> {
			String full = CONFIG_PREFIX + key;
			if (!ja.containsKey(full)) {
				problems.add("ja_jp.json に無い: " + full);
			} else if (!ja.get(full).equals(japanese)) {
				problems.add("ja_jp.json とコードの日本語が違う: " + full + "\n  コード: " + japanese + "\n  言語ファイル: " + ja.get(full));
			}
			if (!en.containsKey(full)) {
				problems.add("en_us.json に無い: " + full);
			}
		});
		for (String key : ja.keySet()) {
			if (key.startsWith(CONFIG_PREFIX) && !used.containsKey(key.substring(CONFIG_PREFIX.length()))) {
				problems.add("コードで使っていないキー: " + key);
			}
		}
		assertTrue(problems.isEmpty(), String.join("\n", problems));
	}

	/** t(キー, 日本語)・intOption など（キー, 名前, 説明, ...） の呼び出しから、キーと日本語を読む。 */
	static Map<String, String> collectConfigScreen(String source) {
		Map<String, String> found = new TreeMap<>();
		Matcher m = Pattern.compile("\\b(t|(?:int|bool|timing|time|name|preset|color)Option)\\(").matcher(source);
		while (m.find()) {
			List<String> args = arguments(source, m.end());
			if (m.group(1).equals("t")) {
				if (args.size() >= 2 && args.get(0) != null && args.get(1) != null) {
					found.put(args.get(0), args.get(1));
				}
			} else if (args.size() >= 3 && args.get(0) != null && args.get(1) != null && args.get(2) != null) {
				found.put(args.get(0), args.get(1));
				found.put(args.get(0) + ".desc", args.get(2));
			}
		}
		return found;
	}

	/** 引数を左から読み、定数の文字列にできたものはその値、できなかったものは null にする。 */
	private static List<String> arguments(String s, int start) {
		List<String> args = new ArrayList<>();
		StringBuilder value = new StringBuilder();
		boolean constant = true;
		boolean empty = true;
		int depth = 0;
		int i = start;
		while (i < s.length()) {
			char c = s.charAt(i);
			if (c == '"') {
				int end = i + 1;
				StringBuilder literal = new StringBuilder();
				while (s.charAt(end) != '"') {
					if (s.charAt(end) == '\\') {
						end++;
						char e = s.charAt(end);
						literal.append(e == 'n' ? '\n' : e);
					} else {
						literal.append(s.charAt(end));
					}
					end++;
				}
				if (depth == 0) {
					value.append(literal);
					empty = false;
				}
				i = end + 1;
				continue;
			}
			if (c == '(' || c == '{' || c == '[') {
				if (depth == 0) {
					constant = false;  // 呼び出しを含む引数は定数にしない
				}
				depth++;
			} else if (c == ')' || c == '}' || c == ']') {
				if (depth == 0) {
					args.add(constant && !empty ? value.toString() : null);
					return args;
				}
				depth--;
			} else if (c == ',' && depth == 0) {
				args.add(constant && !empty ? value.toString() : null);
				value.setLength(0);
				constant = true;
				empty = true;
			} else if (depth == 0 && (Character.isJavaIdentifierStart(c))) {
				int end = i;
				while (end < s.length() && (Character.isJavaIdentifierPart(s.charAt(end)) || s.charAt(end) == '.')) {
					end++;
				}
				String constantValue = resolveConstant(s.substring(i, end));
				if (constantValue == null) {
					constant = false;
				} else {
					value.append(constantValue);
				}
				empty = false;
				i = end;
				continue;
			} else if (depth == 0 && Character.isDigit(c)) {
				constant = false;
				empty = false;
			}
			i++;
		}
		return args;
	}

	/** SpareEarthConfig.定数 の値。それ以外は null。 */
	private static String resolveConstant(String name) {
		String prefix = "SpareEarthConfig.";
		if (!name.startsWith(prefix)) {
			return null;
		}
		try {
			return String.valueOf(SpareEarthConfig.class.getField(name.substring(prefix.length())).get(null));
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	@Test
	void configScreenParser() {
		Map<String, String> found = collectConfigScreen("""
				x.name(t("a", "あ（1, 2）")).description(OptionDescription.of(t("a.desc", "説明" + SpareEarthConfig.WORLD_NAME_MAX_LENGTH + " 文字")));
				t(key + ".desc", desc);
				intOption("b", "名前", "説明 \\"引用\\"", 0, 10, defaults.b, () -> edit.b, v -> edit.b = v);
				""");
		assertEquals(Map.of(
				"a", "あ（1, 2）",
				"a.desc", "説明" + SpareEarthConfig.WORLD_NAME_MAX_LENGTH + " 文字",
				"b", "名前",
				"b.desc", "説明 \"引用\""), found);
	}
}
