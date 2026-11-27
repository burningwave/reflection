/*
 * This file is part of Burningwave Reflection.
 *
 * Author: Roberto Gentili
 *
 * Hosted at: https://github.com/burningwave/reflection
 *
 * --
 *
 * The MIT License (MIT)
 *
 * Copyright (c) 2022 Roberto Gentili
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy of this software and associated
 * documentation files (the "Software"), to deal in the Software without restriction, including without
 * limitation the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or sell copies of
 * the Software, and to permit persons to whom the Software is furnished to do so, subject to the following
 * conditions:
 *
 * The above copyright notice and this permission notice shall be included in all copies or substantial
 * portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR IMPLIED, INCLUDING BUT NOT
 * LIMITED TO THE WARRANTIES OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO
 * EVENT SHALL THE AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY, WHETHER IN
 * AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE
 * OR OTHER DEALINGS IN THE SOFTWARE.
 */
package org.burningwave;


import java.util.Arrays;
import java.util.Collection;

import org.burningwave.function.Function;

/**
 * Utility methods on strings, such as replacing the {@code {}} placeholders of a message with values.
 */
public class Strings {
	/**
	 * The instance of this class.
	 */
	public final static Strings INSTANCE;

	static {
		INSTANCE = new Strings();
	}

	private Strings() {}

	/**
	 * Returns a string with its first character in upper case.
	 *
	 * @param value the string, which must not be empty
	 * @return the string with the first character in upper case
	 */
	public String capitalizeFirstCharacter(String value) {
		return Character.toString(value.charAt(0)).toUpperCase()
		+ value.substring(1, value.length());
	}

	/**
	 * Replaces, in order, the {@code {}} placeholders of a message with the string values of the arguments,
	 * {@code "null"} for the {@code null} ones.
	 *
	 * @param message the message
	 * @param arguments the values of the placeholders
	 * @return the message with the values
	 */
	public String compile(String message, Object... arguments) {
		for (Object obj : arguments) {
			message = message.replaceFirst("\\{\\}", obj == null ? "null" : clear(obj.toString()));
		}
		return message;
	}

	/**
	 * Joins the string values of some {@link Objects} instances with a separator, {@code "null"} for the {@code null}
	 * ones.
	 *
	 * @param <T> not used
	 * @param separator the separator
	 * @param objects the objects
	 * @return the joined string
	 */
	public <T> String join(String separator, Objects... objects) {
		return join(separator, Arrays.asList(objects), null);
	}

	/**
	 * Joins some strings with a separator, {@code "null"} for the {@code null} ones.
	 *
	 * @param <T> not used
	 * @param separator the separator
	 * @param objects the strings
	 * @return the joined string
	 */
	public <T> String join(String separator, String... objects) {
		return join(separator, Arrays.asList(objects), null);
	}

	/**
	 * Joins the string values of the elements of a collection with a separator, {@code "null"} for the {@code null}
	 * ones.
	 *
	 * @param <T> the type of the elements
	 * @param separator the separator
	 * @param objects the elements
	 * @return the joined string
	 */
	public <T> String join(String separator, Collection<T> objects) {
		return join(separator, objects, null);
	}

	/**
	 * Joins the elements of a collection with a separator, converting each of them to a string through a function; the
	 * {@code null} elements become {@code "null"}.
	 *
	 * @param <T> the type of the elements
	 * @param separator the separator
	 * @param objects the elements
	 * @param objectProcessor the function that converts an element to a string, or {@code null} to use its string value
	 * @return the joined string
	 */
	public <T> String join(String separator, Collection<T> objects, Function<T, String> objectProcessor) {
		StringBuffer joiner = new StringBuffer();
		for (T object : objects) {
			if (object != null) {
				if (objectProcessor != null) {
					joiner.append(objectProcessor.apply(object));
				} else {
					joiner.append(object);
				}
			} else {
				joiner.append("null");
			}
			joiner.append(separator);
		}
		String joined = joiner.toString();
		return separator.length() > 0 && joined.length() > 0 ?
			joined.substring(0, joined.length() - separator.length()):
			joined;
	}

	/**
	 * Joins the string values of the elements of an array with a separator, {@code "null"} for the {@code null} ones:
	 * the function is currently not used.
	 *
	 * @param <T> the type of the elements
	 * @param separator the separator
	 * @param argumentTypes the elements
	 * @param function not used
	 * @return the joined string
	 */
	public <T> String join(String separator, T[] argumentTypes, Function<Class<?>, String> function) {
		return join(separator, Arrays.asList(argumentTypes));
	}

	private String clear(String text) {
		return text
		.replace("\\", "\\\\\\")
		.replace("{", "\\{")
		.replace("}", "\\}")
		.replace("(", "\\(")
		.replace(")", "\\)")
		.replace(".", "\\.")
		.replace("$", "\\$");
	}

}
