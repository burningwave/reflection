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
package org.burningwave.reflection;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Utility methods on classes: the wrappers of the primitive types, the assignability between types that also considers
 * the wrappers, the classes of objects and the parts of the class names.
 */
@SuppressWarnings("unchecked")
public class Classes {
	/**
	 * The instance of this class.
	 */
	public static final Classes INSTANCE;

	static {
		INSTANCE = new Classes();
	}

	Constructor<?>[] emptyConstructorsArray;
	Method[] emptyMethodsArray;
	Field[] emtpyFieldsArray;

	private Classes() {
		emtpyFieldsArray = new Field[]{};
		emptyMethodsArray = new Method[]{};
		emptyConstructorsArray = new Constructor<?>[]{};
	}

	/**
	 * Returns the wrapper class of a primitive type, or the class itself if it is not primitive.
	 *
	 * @param cls the class
	 * @return the wrapper class, such as {@link Integer} for {@code int}, or the class itself
	 */
	public Class<?> getClassOrWrapper(Class<?> cls) {
		if (cls.isPrimitive()) {
			if (cls == short.class) {
				return Short.class;
			} else if (cls == int.class) {
				return Integer.class;
			} else if (cls == long.class) {
				return Long.class;
			} else if (cls == float.class) {
				return Float.class;
			} else if (cls == double.class) {
				return Double.class;
			} else if (cls == boolean.class) {
				return Boolean.class;
			} else if (cls == byte.class) {
				return Byte.class;
			} else if (cls == char.class) {
				return Character.class;
			}
		}
		return cls;
	}

	/**
	 * Tells whether a class is the same as another one or a supertype of it, as {@link Class#isAssignableFrom(Class)}
	 * does, after replacing the primitive types with their wrappers.
	 *
	 * @param cls_01 the class that receives the value
	 * @param cls_02 the class of the value
	 * @return {@code true} if a value of the second class can be assigned to the first one
	 */
	public boolean isAssignableFrom(Class<?> cls_01, Class<?> cls_02) {
		return getClassOrWrapper(cls_01).isAssignableFrom(getClassOrWrapper(cls_02));
	}

	/**
	 * Returns the class of an object.
	 *
	 * @param <T> the type of the object
	 * @param object the object
	 * @return the class, or {@code null} if the object is {@code null}
	 */
	public <T> Class<T> retrieveFrom(Object object) {
		return object != null ? (Class<T>)object.getClass() : null;
	}

	/**
	 * Returns the classes of some objects: the class of a {@code null} object is {@code null}, and a {@code null} array
	 * gives an array with a single {@code null} element.
	 *
	 * @param objects the objects
	 * @return the classes
	 */
	public Class<?>[] retrieveFrom(Object... objects) {
		Class<?>[] classes = null;
		if (objects != null) {
			classes = new Class[objects.length];
			for (int i = 0; i < objects.length; i++) {
				if (objects[i] != null) {
					classes[i] = retrieveFrom(objects[i]);
				}
			}
		} else {
			classes = new Class[]{null};
		}
		return classes;
	}

	/**
	 * Returns the package name of a class from its fully qualified name.
	 *
	 * @param className the fully qualified name of the class
	 * @return the package name, or {@code null} if the class is in the default package
	 */
	public String retrievePackageName(String className) {
		String packageName = null;
		if (className.contains(("."))) {
			packageName = className.substring(0, className.lastIndexOf("."));
		}
		return packageName;
	}

	/**
	 * Returns the simple name of a class from its name: the part after the last dot and, for a nested class, after the
	 * last {@code $}.
	 *
	 * @param className the name of the class
	 * @return the simple name
	 */
	public String retrieveSimpleName(String className) {
		String classSimpleName = null;
		if (className.contains(("."))) {
			classSimpleName = className.substring(className.lastIndexOf(".")+1);
		} else {
			classSimpleName = className;
		}
		if (classSimpleName.contains("$")) {
			classSimpleName = classSimpleName.substring(classSimpleName.lastIndexOf("$")+1);
		}
		return classSimpleName;
	}

}
