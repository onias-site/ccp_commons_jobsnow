package com.ccp.decorators;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Base64.Decoder;
import java.util.Base64.Encoder;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.ccp.constants.CcpOtherConstants;
import java.util.stream.Stream;

/**
 * Decorator specialized in text manipulation and analysis: accent removal, random
 * token generation, padding, capitalization, case conversion, regex validation, sanitization for
 * search, Base64 encode/decode and resolution of templates with variables.
 */
public class CcpTextDecorator implements CcpDecorator<String> {
	/** Source of the characters of {@link #generateToken(long)}; one instance, safe to share between threads. */
	private static final SecureRandom TOKEN_RANDOM = new SecureRandom();

	/** The wrapped text. */
	public final String content;

	/**
	 * Wraps the text.
	 */
	protected CcpTextDecorator(String content) {
		this.content = content;
	}

	/**
	 * Pads the text on the left with the character {@code complement} until it reaches the length {@code length}.
	 */
	public CcpTextDecorator completeLeft(char complement, int length) {
		int contentLength = this.content.length();
		int missingCharacters = length - contentLength;
		boolean alreadyLongEnough = (missingCharacters )<=0;
		if(alreadyLongEnough) {
			return this;
		}
		String padding = "";
		for(int k = this.content.length(); k < length; k++) {
			padding += complement;
		}
		String complete = padding + this.content;
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(complete);
		return ccpTextDecorator;
	}

	/**
	 * Removes accents and diacritics and then every character that is not a word character ({@code [a-zA-Z0-9_]}),
	 * whitespace, {@code .}, {@code ,}, {@code +}, {@code -} or {@code #}. Note that characters such as {@code @},
	 * {@code /} and {@code :} are removed as well.
	 * @return the text without accents and special characters
	 */
	public CcpTextDecorator stripAccents() {

		String hashPlaceholder = "__charp__";
		String contentReplace = this.content.replace("#", hashPlaceholder);
		String normalizedText = Normalizer.normalize(contentReplace, Normalizer.Form.NFD);
		String withoutDiacritics = normalizedText.replaceAll("[\\p{InCombiningDiacriticalMarks}]", "");
		normalizedText = withoutDiacritics.replaceAll("[^\\w\\s.,+-]", "");
		String restoredText = normalizedText.replace(hashPlaceholder, "#");
		CcpTextDecorator strippedText = new CcpTextDecorator(restoredText);
		return strippedText;
	}

	/**
	 * The Unicode blocks whose letters and digits are only styled forms of the plain ones: the bold, italic, script,
	 * double-struck and monospace alphabets that LinkedIn posts borrow to highlight words, the circled and parenthesized
	 * letters and the fullwidth forms.
	 */
	private static final Set<Character.UnicodeBlock> STYLED_LETTER_BLOCKS = Set.of(
			Character.UnicodeBlock.MATHEMATICAL_ALPHANUMERIC_SYMBOLS,
			Character.UnicodeBlock.ENCLOSED_ALPHANUMERICS,
			Character.UnicodeBlock.ENCLOSED_ALPHANUMERIC_SUPPLEMENT,
			Character.UnicodeBlock.HALFWIDTH_AND_FULLWIDTH_FORMS
	);

	/**
	 * Replaces the styled letters and digits ({@code 𝐒𝐨𝐩𝐡𝐢𝐬}, {@code 𝗝𝗮𝘃𝗮}, {@code Ⓢ}, {@code ｊａｖａ}) by the plain ones
	 * ({@code Sophis}, {@code Java}, {@code S}, {@code java}), by the compatibility normalization (NFKC) of each one of
	 * their characters. The other characters are kept as they are: unlike a normalization of the whole text, {@code ™}
	 * does not become {@code TM}, {@code ²} does not become {@code 2} and the accents stay.
	 * <p>
	 * Since 2026-12-08: upper case alone does not turn those characters into letters, so a skill written in them was not
	 * found in the text of a job posting.
	 * @return the text with plain letters and digits in place of the styled ones
	 */
	public CcpTextDecorator replaceStyledLettersByPlainOnes() {
		int[] codePoints = this.content.codePoints().toArray();
		StringBuilder plainText = new StringBuilder();
		for (int codePoint : codePoints) {
			String character = Character.toString(codePoint);
			Character.UnicodeBlock block = Character.UnicodeBlock.of(codePoint);
			boolean styled = block != null && STYLED_LETTER_BLOCKS.contains(block);
			if(false == styled) {
				plainText.append(character);
				continue;
			}
			String plainCharacter = Normalizer.normalize(character, Normalizer.Form.NFKC);
			plainText.append(plainCharacter);
		}
		String plainContent = plainText.toString();
		CcpTextDecorator plainLettersText = new CcpTextDecorator(plainContent);
		return plainLettersText;
	}

	/**
	 * Extracts, from left to right, the substrings that start at {@code beginDelimiter} and end at the next
	 * {@code endDelimiter} (both included). The end delimiter is searched after the begin delimiter, so both may be the
	 * same text; a piece that is opened and never closed is ignored.
	 * <p>
	 * Until 2026-10-07 the end delimiter was searched from the start of the remaining text and its absence was not
	 * detected ({@code -1} plus its length is never negative): an end delimiter before the begin one, or a piece never
	 * closed, raised {@code StringIndexOutOfBoundsException}, returned a wrong piece or looped forever adding empty pieces.
	 * @param beginDelimiter text that opens a piece
	 * @param endDelimiter text that closes a piece
	 * @return the pieces found, delimiters included
	 */
	public List<String> getPieces(String beginDelimiter, String endDelimiter) {
		int beginIndex = 0;
		int endIndex = 0;
		String str = this.content;
		List<String> list = new ArrayList<>();
		while(true) {
			beginIndex = str.indexOf(beginDelimiter);
			boolean beginDelimiterNotFound = beginIndex < 0;
			if(beginDelimiterNotFound) {
				return list;
			}
			int beginDelimiterLength = beginDelimiter.length();
			int searchEndFrom = beginIndex + beginDelimiterLength;
			int endDelimiterIndex = str.indexOf(endDelimiter, searchEndFrom);
			boolean endDelimiterNotFound = endDelimiterIndex < 0;

			if(endDelimiterNotFound) {
				return list;
			}
			int endDelimiterLength = endDelimiter.length();
			endIndex = endDelimiterIndex + endDelimiterLength;
			// only two empty delimiters make an empty piece at the start, which would never move the text forward
			boolean textDoesNotMoveForward = endIndex == 0;

			if(textDoesNotMoveForward) {
				return list;
			}
			String substring = str.substring(beginIndex, endIndex);
			list.add(substring);
			str = str.substring(endIndex);
		}
	}

	/**
	 * Splits the text by the delimiter and filters the pieces by the predicate.
	 */
	public List<String> getPieces(Predicate<String> predicate, String delimiter){
		String[] split = this.content.split(delimiter);
		List<String> asList = Arrays.asList(split);
		Stream<String> stream = asList.stream();
		var filteredPieces = stream.filter(predicate);
		List<String> matchingPieces = filteredPieces.collect(Collectors.toList());
		return matchingPieces;
	}

	/**
	 * Removes the pieces that satisfy the predicate, replacing them with a space.
	 */
	public CcpTextDecorator removePieces(Predicate<String> predicate, String delimiter) {
		List<String> pieces = this.getPieces(predicate, delimiter);
		CcpTextDecorator ccpTextDecorator = this.removePieces(pieces);
		return ccpTextDecorator;
	}

	/**
	 * Replaces all occurrences of {@code oldText} with {@code newText}.
	 */
	public CcpTextDecorator replace(String oldText, String newText) {
		String replacedText = this.content.replace(oldText, newText);
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(replacedText);
		return ccpTextDecorator;
	}

	/**
	 * Removes all substrings delimited by {@code beginDelimiter} and {@code endDelimiter}.
	 */
	public CcpTextDecorator removePieces(String beginDelimiter, String endDelimiter) {
		List<String> pieces = this.getPieces(beginDelimiter, endDelimiter);
		CcpTextDecorator ccpTextDecorator = this.removePieces(pieces);
		return ccpTextDecorator;
	}

	/**
	 * Removes from the string each substring of the given list.
	 */
	public CcpTextDecorator removePieces(List<String> pieces) {
		String str = this.content;
		for (String piece : pieces) {
			str = str.replace(piece, " ");
		}
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(str);
		return ccpTextDecorator;
	}

	/**
	 * Generates a random token of {@code charactersSize} characters picked, with repetition, from the current content,
	 * which works as the alphabet. The characters come from a {@code SecureRandom}: the tokens guard the login and the
	 * password creation, and until 2026-10-06 they came from {@code java.util.Random}, whose next values can be predicted
	 * from a few observed ones.
	 * @param charactersSize the size of the token
	 * @return the token
	 */
	public CcpTextDecorator generateToken(long charactersSize) {

		SecureRandom random = TOKEN_RANDOM;
		char[] charArray = this.content.toCharArray();
		StringBuilder sb = new StringBuilder();

		for (int k = 0; k < charactersSize; k++) {

			int randomIndex = random.nextInt(charArray.length);

			char randomCharacter = charArray[randomIndex];
			sb.append(randomCharacter);
		}
		String token = sb.toString();

		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(token);
		return ccpTextDecorator;
	}

	/**
	 * Decodes the Base64 string and returns it as a {@code ByteArrayInputStream}.
	 */
	public InputStream getByteArrayInputStream() {
		byte[] byteArrayFromBase64String = this.getByteArrayFromBase64String();
		ByteArrayInputStream inputStream = new ByteArrayInputStream(byteArrayFromBase64String);
		return inputStream;
	}

	/**
	 * Decodes the Base64 string (supporting the {@code data:xxx,base64} prefix) and returns the byte array.
	 */
	public byte[] getByteArrayFromBase64String() {
		String[] split = this.content.split(",");
		String str = split[0];
		boolean hasDataPrefix = split.length > 1;

		if (hasDataPrefix) {
			str = split[1];
		}

		String base64 = str;

		Decoder decoder = Base64.getDecoder();

		byte[] byteArray = decoder.decode(base64);
		return byteArray;
	}

	/**
	 * Alias of {@code getByteArrayInputStream}.
	 */
	public  ByteArrayInputStream getParameterAsByteArrayInputStream() {

		byte[] byteArray = this.getByteArrayFromBase64String();

		ByteArrayInputStream byteArrayInputStream = new ByteArrayInputStream(byteArray);

		return byteArrayInputStream;

	}



	/**
	 * Replaces the {@code {fieldName}} placeholders with the corresponding values of the parameters JSON.
	 * Also supports the dynamic function {@code {currentTimeMillis()}}.
	 */
	public CcpTextDecorator resolveTemplate(CcpJsonRepresentation parameters) {
		Map<String, Object> content = parameters.getContent();
		Set<String> keySet = content.keySet();
		String message = new String(this.content);
		for (String key : keySet) {
			CcpFieldName ccpFieldName = new CcpFieldName(key);
			String value = parameters.getAsString(ccpFieldName);
			String placeholderStart = "{" + key;
			String placeholder = placeholderStart + "}";
			message = message.replace(placeholder, value);
		}

		CcpTemplateFunctions[] templateExpressions = CcpTemplateFunctions.values();

		for (CcpTemplateFunctions templateExpression : templateExpressions) {
			String value = templateExpression.get();
			String functionPlaceholderStart = "{" + templateExpression;
			String functionPlaceholder = functionPlaceholderStart + "()}";
			message = message.replace(functionPlaceholder, value);
		}
		CcpTextDecorator resolvedTemplate = new CcpTextDecorator(message);

		return resolvedTemplate;
	}

	/**
	 * Recursively removes every {@code c} character from the start of the string.
	 */
	public CcpTextDecorator removeStartingCharacters( char c) {
		String characterAsString = "" + c;
		boolean startsWith = this.content.startsWith(characterAsString);
		boolean doesNotStartWithCharacter = false == startsWith;

		if(doesNotStartWithCharacter) {
			return this;
		}

		String substring = this.content.substring(1);
		CcpTextDecorator textWithoutFirstCharacter = new CcpTextDecorator(substring);
		CcpTextDecorator removeStartingCharacters = textWithoutFirstCharacter.removeStartingCharacters(c);
		return removeStartingCharacters;
	}

	/**
	 * Recursively removes every {@code c} character from the end of the string.
	 */
	public CcpTextDecorator removeEndingCharacters(char c) {
		String characterAsString = "" + c;
		boolean endsWith = this.content.endsWith(characterAsString);
		boolean doesNotEndWithCharacter = false == endsWith;

		if(doesNotEndWithCharacter) {
			return this;
		}
		int contentLength = this.content.length();
		int lastCharacterIndex = contentLength - 1;

		String substring = this.content.substring(0, lastCharacterIndex);
		CcpTextDecorator textWithoutLastCharacter = new CcpTextDecorator(substring);
		CcpTextDecorator removed = textWithoutLastCharacter.removeEndingCharacters(c);
		return removed;
	}

	/**
	 * Checks whether the text is a valid JSON object.
	 */
	public boolean isValidSingleJson() {
		try {
			new CcpJsonRepresentation(this.content);
			return true;
		} catch (CcpErrorJsonInvalid e) {
			return false;
		}
	}

	/**
	 * Returns the internal text.
	 */
	public String toString() {
		return this.content;
	}

	/**
	 * Encodes the text in Base64, writing the bytes as UTF-8 (the inverse of {@link #fromBase64()}; until 2026-11-15 the
	 * bytes came in the charset of the platform, which on Windows broke the accents of a message decoded as UTF-8).
	 */
	public CcpTextDecorator asBase64() {
		byte[] bytes = this.content.getBytes(StandardCharsets.UTF_8);
		Encoder encoder = Base64.getEncoder();
		String encodeToString = encoder.encodeToString(bytes);
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(encodeToString);
		return ccpTextDecorator;
	}

	/**
	 * Decodes the Base64 text (the inverse of {@link #asBase64()}), reading the bytes as UTF-8.
	 * @return the decoded text
	 */
	public CcpTextDecorator fromBase64() {
		byte[] decodedBytes = this.getByteArrayFromBase64String();
		String decodedText = new String(decodedBytes, StandardCharsets.UTF_8);
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(decodedText);
		return ccpTextDecorator;
	}

	/**
	 * Converts {@code snake_case} text to {@code CamelCase}.
	 */
	public CcpTextDecorator toCamelCase() {
		String[] split = this.content.split("_");
		List<String> asList = Arrays.asList(split);
		StringBuilder sb = new StringBuilder();
		for (String string : asList) {
			CcpStringDecorator ccpStringDecorator = new CcpStringDecorator(string);
			CcpTextDecorator ccpStringDecoratorText = ccpStringDecorator.text();
			CcpTextDecorator capitalizedText = ccpStringDecoratorText.capitalize();
			String capitalizedWord = capitalizedText.content;
			sb.append(capitalizedWord);
		}
		String camelCaseText = sb.toString();
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator( camelCaseText);
		return ccpTextDecorator;
	}

	/**
	 * Converts {@code CamelCase} text to {@code snake_case}.
	 */
	public CcpTextDecorator toSnakeCase() {
		char[] charArray = this.content.toCharArray();
		StringBuilder sb = new StringBuilder(this.content);
		int k = 0;
		int insertedUnderscores = 0;
		for (char c : charArray) {
			boolean isFirstCharacter = k == 0;
			if(isFirstCharacter) {
				k++;
				continue;
			}
			boolean isBeforeUpperCase = c < 'A';

			if(isBeforeUpperCase) {
				k++;
				continue;
			}
			boolean isAfterUpperCase = c > 'Z';
			if(isAfterUpperCase) {
				k++;
				continue;
			}
			int insertPosition = k++ + insertedUnderscores++;
			sb.insert(insertPosition, "_");
		}
		String snakeCaseText = sb.toString();
		String toLowerCase = snakeCaseText.toLowerCase();
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(toLowerCase);
		return ccpTextDecorator;
	}

	/**
	 * Puts the first letter in upper case and the rest in lower case.
	 */
	public CcpTextDecorator capitalize() {
		String contentTrim = this.content.trim();
		boolean contentTrimEmpty = contentTrim.isEmpty();

		if(contentTrimEmpty) {
			CcpTextDecorator ccpTextDecorator = new CcpTextDecorator("");
			return ccpTextDecorator;
		}
		String firstLetter = this.content.substring(0, 1);
		String substring = this.content.substring(1);
		String upperCase = firstLetter.toUpperCase();
		String lowerCase = substring.toLowerCase();
		String complete = upperCase + lowerCase;
		CcpTextDecorator ccpTextDecorator = new CcpTextDecorator(complete);
		return ccpTextDecorator;
	}

	/**
	 * Returns the text length wrapped in a {@code CcpNumberDecorator}.
	 */
	public CcpNumberDecorator lenght() {
		int contentLength = content.length();
		String lengthAsString = "" + contentLength;
		CcpNumberDecorator ccpNumberDecorator = new CcpNumberDecorator(lengthAsString);
		return ccpNumberDecorator;
	}

	/**
	 * Checks whether the text matches the regular expression (case insensitive).
	 */
	public boolean regexMatches(String regex) {
		Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE);
		Matcher matcher = pattern.matcher(this.content);
		boolean found = matcher.find();
		return found;
	}

	/**
	 * Checks whether the text contains the phrase, using sanitization by the default delimiters and word comparison.
	 */
	public boolean contains(String phrase) {
		boolean contains = this.contains(CcpOtherConstants.DELIMITERS_ARRAY, phrase);
		return contains;
	}

	/**
	 * Checks whether the text contains the phrase, using custom delimiters.
	 */
	public boolean contains(String[] delimiters, String phrase) {
		CcpTextDecorator sanitizedText = this.sanitize(delimiters);
		CcpTextDecorator phraseDecorator = new CcpTextDecorator(phrase);
		CcpTextDecorator sanitizedPhrase = phraseDecorator.sanitize(delimiters);
		String upperCaseText = sanitizedText.content.toUpperCase();
		String upperCasePhrase = sanitizedPhrase.content.toUpperCase();
		boolean containsPhrase = upperCaseText.contains(upperCasePhrase);
		boolean notContained = false == containsPhrase;

		if(notContained) {
			return false;
		}

		List<String> textWords = sanitizedText.split();
		List<String> phraseWords = sanitizedPhrase.split();

		boolean containsAll = textWords.containsAll(phraseWords);
		return containsAll;
	}

	/**
	 * Splits the text by single spaces.
	 * @return the words
	 */
	private List<String> split(){
		String[] split = this.content.split(" ");
		List<String> asList = Arrays.asList(split);
		return asList;
	}

	/**
	 * Replaces the default delimiters with a space and converts to upper case without accents.
	 */
	public CcpTextDecorator sanitize() {
		CcpTextDecorator sanitize = this.sanitize(CcpOtherConstants.DELIMITERS_ARRAY);
		return sanitize;
	}

	/**
	 * Replaces the custom delimiters with a space and converts to upper case without accents.
	 */
	public CcpTextDecorator sanitize(String[] delimiters) {
		String text = this.content;
		for (String delimiter : delimiters) {
			text = text.replace(delimiter, " ");
		}
		String upperCase = text.toUpperCase();
		CcpStringDecorator upperCaseDecorator = new CcpStringDecorator(upperCase);
		CcpTextDecorator upperCaseText = upperCaseDecorator.text();
		CcpTextDecorator sanitizedText = upperCaseText.stripAccents();
		return sanitizedText;
	}

	/**
	 * Returns the internal text.
	 */
	public String getContent() {
		return this.content;
	}

}
