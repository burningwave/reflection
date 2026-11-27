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


import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.burningwave.Classes;
import org.burningwave.Strings;
import org.burningwave.Throwables;




/**
 * Finds fields and reads and writes their values, also when they are not accessible. The methods that receive a field
 * name search it in the class of the target object, then in its interfaces and superclasses, and make it accessible;
 * the found fields are cached. The values are read and written through {@link Facade}, so through the JVM driver when
 * it is enabled, which also works on the final fields:
 * <pre>{@code
 * String value = Fields.INSTANCE.get(object, "privateField");
 * Fields.INSTANCE.set(object, "privateField", "new value");
 * Map<Field, ?> allValues = Fields.INSTANCE.getAll(object);
 * }</pre>
 */
public class Fields extends Members.Handler<Field, FieldCriteria> {

	/**
	 * The instance of this class.
	 */
	public static final Fields INSTANCE;

	static {
		INSTANCE = new Fields();
	}

	private Fields() {}

	/**
	 * Returns all the fields of a class and of its hierarchy, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @return the fields
	 */
	public Collection<Field> findAllAndMakeThemAccessible(
		Class<?> targetClass
	) {
		String cacheKey = getCacheKey(targetClass, Members.ALL_FOR_CLASS, (Class<?>[])null);
		return Cache.INSTANCE.uniqueKeyForAllFields.getOrUploadIfAbsent(
			cacheKey,
			() ->
				findAllAndMakeThemAccessible(
					FieldCriteria.forEntireClassHierarchy(), targetClass
				)
		);
	}

	/**
	 * Returns all the fields with a given name in a class and in its hierarchy, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @param fieldName the name of the fields
	 * @return the fields
	 */
	public Collection<Field> findAllByExactNameAndMakeThemAccessible(
		Class<?> targetClass,
		String fieldName
	) {
		return findAllByExactNameAndMakeThemAccessible(targetClass, fieldName, null);
	}

	/**
	 * Returns all the fields with a given name, whose type can hold a value of a given type, in a class and in its
	 * hierarchy, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @param fieldName the name of the fields
	 * @param valueType the type of the value, or {@code null} for any type
	 * @return the fields
	 */
	public Collection<Field> findAllByExactNameAndMakeThemAccessible(
		Class<?> targetClass,
		String fieldName,
		Class<?> valueType
	) {
		String cacheKey = getCacheKey(targetClass, "equals " + fieldName, valueType);
		return Cache.INSTANCE.uniqueKeyForAllFields.getOrUploadIfAbsent(
			cacheKey,
			() ->
				findAllAndMakeThemAccessible(
					FieldCriteria.forEntireClassHierarchy().allThoseThatMatch(field -> {
						if (valueType == null) {
							return field.getName().equals(fieldName);
						} else {
							return field.getName().equals(fieldName) && Classes.INSTANCE.isAssignableFrom(field.getType(), valueType);
						}
					}), targetClass
				)
		);
	}

	/**
	 * Returns the first field with a given name in a class and in its hierarchy, made accessible. If there is no such
	 * field, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param targetClass the class
	 * @param fieldName the name of the field
	 * @return the field
	 */
	public Field findFirstAndMakeItAccessible(Class<?> targetClass, String fieldName) {
		return findFirstAndMakeItAccessible(targetClass, fieldName, null);
	}

	/**
	 * Returns the first field with a given name, whose type can hold a value of a given type, in a class and in its
	 * hierarchy, made accessible. If there is no such field, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param targetClass the class
	 * @param fieldName the name of the field
	 * @param fieldTypeOrSubType the type of the field or a subtype of it, or {@code null} for any type
	 * @return the field
	 */
	public Field findFirstAndMakeItAccessible(Class<?> targetClass, String fieldName, Class<?> fieldTypeOrSubType) {
		Collection<Field> members = findAllByExactNameAndMakeThemAccessible(targetClass, fieldName, fieldTypeOrSubType);
		if (members.size() < 1) {
			Throwables.INSTANCE.throwException(
				new NoSuchFieldException(
					Strings.INSTANCE.compile("Field {} not found in {} hierarchy", fieldName, targetClass.getName())
				)
			);
		}
		return members.stream().findFirst().get();
	}

	/**
	 * Returns the only field with a given name in a class and in its hierarchy, made accessible. If there is no such
	 * field, or there is more than one, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param targetClass the class
	 * @param memberName the name of the field
	 * @return the field
	 */
	public Field findOneAndMakeItAccessible(Class<?> targetClass, String memberName) {
		Collection<Field> members = findAllByExactNameAndMakeThemAccessible(targetClass, memberName, null);
		if (members.size() != 1) {
			Throwables.INSTANCE.throwException(
				new NoSuchFieldException(
						Strings.INSTANCE.compile("Field {} not found or found more than one field in {} hierarchy", memberName, targetClass.getName())
				)
			);
		}
		return members.stream().findFirst().get();
	}

	/**
	 * Returns the value of a field of an object, read through {@link Facade#getFieldValue(Object, Field)}.
	 *
	 * @param <T> the type of the value
	 * @param target the object, or {@code null} for a static field
	 * @param field the field
	 * @return the value of the field
	 */
	public <T> T get(Object target, Field field) {
		return Facade.INSTANCE.getFieldValue(target, field);
	}

	/**
	 * Returns the value of a field, found by name in the class of an object and in its hierarchy. If the field does not
	 * exist, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param <T> the type of the value
	 * @param target the object
	 * @param fieldName the name of the field
	 * @return the value of the field
	 */
	public <T> T get(Object target, String fieldName) {
		return get(target, findFirstAndMakeItAccessible(Classes.INSTANCE.retrieveFrom(target), fieldName, null));
	}

	/**
	 * Returns the values of the fields of an object that match a criteria; the static fields are read without the
	 * object.
	 *
	 * @param criteria the field criteria
	 * @param target the object
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAll(FieldCriteria criteria, Object target) {
		return getAll(() -> findAllAndMakeThemAccessible(criteria, Classes.INSTANCE.retrieveFrom(target)), target);
	}

	/**
	 * Returns the values of all the fields of the class of an object and of its hierarchy, static fields included.
	 *
	 * @param target the object
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAll(Object target) {
		return getAll(() -> findAllAndMakeThemAccessible(Classes.INSTANCE.retrieveFrom(target)), target);
	}

	/**
	 * Returns the values of the fields of an object that match a criteria, all read with the object through
	 * {@link Facade#getFieldValue(Object, Field)}.
	 *
	 * @param criteria the field criteria
	 * @param target the object
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAllDirect(FieldCriteria criteria, Object target) {
		return getAllDirect(() -> findAllAndMakeThemAccessible(criteria, Classes.INSTANCE.retrieveFrom(target)), target);
	}


	/**
	 * Returns the values of all the fields of the class of an object and of its hierarchy, all read with the object
	 * through {@link Facade#getFieldValue(Object, Field)}.
	 *
	 * @param target the object
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAllDirect(Object target) {
		return getAllDirect(() -> findAllAndMakeThemAccessible(Classes.INSTANCE.retrieveFrom(target)), target);
	}

	/**
	 * Returns the values of all the static fields of a class and of its hierarchy.
	 *
	 * @param targetClass the class
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAllStatic(Class<?> targetClass) {
		return getAll(() -> findAllAndMakeThemAccessible(targetClass), null);
	}

	/**
	 * Returns the values of all the fields of a class and of its hierarchy, read through
	 * {@link Facade#getFieldValue(Object, Field)} without a target object: unlike {@link #getAllStatic(Class)}, it does
	 * not skip the instance fields.
	 *
	 * @param targetClass the class
	 * @return the values, mapped by field
	 */
	public Map<Field, ?> getAllStaticDirect(Class<?> targetClass) {
		return getAllDirect(() -> findAllAndMakeThemAccessible(targetClass), null);
	}

	/**
	 * Returns the value of a static field, found by name in a class and in its hierarchy. If the field does not exist,
	 * this method throws a {@link NoSuchFieldException}.
	 *
	 * @param <T> the type of the value
	 * @param targetClass the class
	 * @param fieldName the name of the field
	 * @return the value of the field
	 */
	public <T> T getStatic(Class<?> targetClass, String fieldName) {
		return getStatic(findFirstAndMakeItAccessible(targetClass, fieldName, null));
	}

	/**
	 * Returns the value of a static field.
	 *
	 * @param <T> the type of the value
	 * @param field the static field
	 * @return the value of the field
	 */
	public <T> T getStatic(Field field) {
		return get(null, field);
	}

	/**
	 * Sets the value of a field of an object through {@link Facade#setFieldValue(Object, Field, Object)}, which also
	 * works on the final fields when the JVM driver is enabled.
	 *
	 * @param target the object, or {@code null} for a static field
	 * @param field the field
	 * @param value the value
	 */
	public void set(Object target, Field field, Object value) {
		Facade.INSTANCE.setFieldValue(target, field, value);
	}

	/**
	 * Sets the value of a field, found by name in the class of an object and in its hierarchy among the fields whose
	 * type can hold the value. If the field does not exist, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param target the object
	 * @param fieldName the name of the field
	 * @param value the value
	 */
	public void set(Object target, String fieldName, Object value) {
		set(Classes.INSTANCE.retrieveFrom(target), target, fieldName, value);
	}

	/**
	 * Sets the value of a static field, found by name in a class and in its hierarchy among the fields whose type can
	 * hold the value. If the field does not exist, this method throws a {@link NoSuchFieldException}.
	 *
	 * @param targetClass the class
	 * @param fieldName the name of the field
	 * @param value the value
	 */
	public void setStatic(Class<?> targetClass, String fieldName, Object value) {
		set(targetClass, null, fieldName, value);
	}

	/**
	 * Sets the value of a static field.
	 *
	 * @param field the static field
	 * @param value the value
	 */
	public void setStatic(Field field, Object value) {
		set(null, field, value);
	}

	private Map<Field, Object> getAll(Supplier<Collection<Field>> fieldsSupplier, Object target) {
		Map<Field, Object> fieldValues = new HashMap<>();
		for (Field field : fieldsSupplier.get()) {
			if (target != null) {
				fieldValues.put(
					field,
					get(
						Modifier.isStatic(field.getModifiers()) ? null : target, field
					)
				);
			} else if (Modifier.isStatic(field.getModifiers())) {
				fieldValues.put(
					field,
					get(null, field)
				);
			}
		}
		return fieldValues;
	}

	private Map<Field, ?> getAllDirect(Supplier<Collection<Field>> fieldsSupplier, Object target) {
		Map<Field, ?> fieldValues = new HashMap<>();
		for (Field field : fieldsSupplier.get()) {
			fieldValues.put(
				field,
				Facade.INSTANCE.getFieldValue(target, field)
			);
		}
		return fieldValues;
	}

	private void set(Class<?> targetClass, Object target, String fieldName, Object value) {
		set(target, findFirstAndMakeItAccessible(targetClass, fieldName, Classes.INSTANCE.retrieveFrom(value)), value);
	}

	/**
	 * Thrown when a field is not found: unlike {@link java.lang.NoSuchFieldException}, it is unchecked.
	 */
	public static class NoSuchFieldException extends RuntimeException {

		private static final long serialVersionUID = 3656790511956737635L;

		/**
		 * Creates the exception.
		 *
		 * @param message the detail message
		 */
		public NoSuchFieldException(String message) {
			super(message);
		}

	}

}
