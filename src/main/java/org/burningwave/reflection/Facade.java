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

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodHandles.Lookup;
import java.lang.invoke.MethodType;
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.burningwave.Strings;
import org.burningwave.Throwables;
import org.burningwave.function.Handler;
import org.burningwave.function.ThrowingBiConsumer;
import org.burningwave.function.ThrowingBiFunction;
import org.burningwave.function.ThrowingFunction;
import org.burningwave.function.ThrowingSupplier;
import org.burningwave.function.ThrowingTriConsumer;
import org.burningwave.function.ThrowingTriFunction;

/**
 * The access point of the library to the reflection of the JVM: it retrieves the members declared by a class, makes
 * them accessible, reads and writes the fields, invokes the methods and the constructors and supplies a lookup with
 * full access to a class. Each operation is tried through the JVM driver of ToolFactory, when it is enabled, then
 * through the reflection API and then through the reflection API after making the member accessible: the first way that
 * succeeds gives the result and, if all of them fail, the exception of the last one is thrown, even though the methods
 * do not declare it.
 * <p>
 * The JVM driver is enabled by default and is created when this class is initialized: if it cannot be created, for
 * example because ToolFactory JVM Driver is not available, a message is printed on the standard error and only the
 * reflection API is used. {@link Configuration#disableDriver()} disables it before the initialization and
 * {@link #enableDriver()} creates it afterwards, if needed; in this version {@link #disableDriver()} has no effect:
 * <pre>{@code
 * Facade.Configuration.disableDriver();
 * Field[] fields = Facade.INSTANCE.getDeclaredFields(MyClass.class);
 * }</pre>
 */
@SuppressWarnings("unchecked")
public class Facade {
	/**
	 * The configuration of {@link Facade}, which must be set before the class {@link Facade} is initialized: after
	 * that, it cannot be changed.
	 */
	public static final class Configuration {

		/**
		 * The keys of the configuration values.
		 */
		public static final class Key {

			private static final String JVM_DRIVER_ENABLED = "jvm-driver.enabled";

			private Key() {}
		}

		private static boolean freezed;
		private static Map<String, Object> values;

		static {
			values = new LinkedHashMap<>();
			putConfigurationValue(Configuration.Key.JVM_DRIVER_ENABLED, true);
		}

		private Configuration() {}

		/**
		 * Disables the JVM driver, so that {@link Facade} uses only the reflection API. If the class {@link Facade} has
		 * already been initialized, this method throws an {@link UnsupportedOperationException}.
		 */
		public static void disableDriver() {
			putConfigurationValue(Configuration.Key.JVM_DRIVER_ENABLED, false);
		}

		private static Map<String, Object> freezeAndGet() {
			if (!freezed) {
				values = Collections.unmodifiableMap(Configuration.values);
			}
			return values;
		}

		private static void putConfigurationValue(final String key, final Object value) {
			try {
				values.put(key, value);
			} catch (final UnsupportedOperationException exc) {
				throw new UnsupportedOperationException("Cannot add configuration value after that the " + Facade.class.getSimpleName() + " has been initialized");
			}
		}

	}

	/**
	 * The instance of this class.
	 */
	public static final Facade INSTANCE;

	private static Object driver;

	private static ThrowingBiFunction<MethodHandles.Lookup, Class<?>, MethodHandles.Lookup, Throwable> privateLookupIn;

	static {
		if ((boolean)Configuration.freezeAndGet().get(Configuration.Key.JVM_DRIVER_ENABLED)) {
			try {
				driver = io.github.toolfactory.jvm.Driver.Factory.getNewDynamic();
			} catch (final Throwable exc) {
				System.err.println(Strings.INSTANCE.compile("JVM driver not instantiated: {}", exc.getMessage()));
			}
		}
		final MethodHandles.Lookup consulter = MethodHandles.lookup();
		final MethodHandle privateLookupIn = Handler.getFirst(
			new ThrowingSupplier<MethodHandle, ReflectiveOperationException>() {
				@Override
				public MethodHandle get() throws ReflectiveOperationException {
					return consulter.findStatic(
						MethodHandles.class,
						"privateLookupIn",
						MethodType.methodType(MethodHandles.Lookup.class, Class.class, MethodHandles.Lookup.class)
					);
				}
			},
			new ThrowingSupplier<MethodHandle, ReflectiveOperationException>() {
				@Override
				public MethodHandle get() throws ReflectiveOperationException {
					return consulter.findStatic(
						Class.forName(Facade.class.getPackage().getName() + ".ConsulterHandlerForJava7"),
						"privateLookupIn",
						MethodType.methodType(MethodHandles.Lookup.class, Class.class, MethodHandles.Lookup.class)
					);
				}
			}
		);
		Facade.privateLookupIn = new ThrowingBiFunction<Lookup, Class<?>, Lookup, Throwable>() {
			@Override
			public Lookup apply(final Lookup clazz, final Class<?> cons) throws Throwable {
				return (MethodHandles.Lookup)privateLookupIn.invokeWithArguments(cons, clazz);
			}
		};
		INSTANCE = new Facade();
	}

	private Collection<ThrowingBiConsumer<AccessibleObject, Boolean, Throwable>> accessibleSetters;
	private Collection<ThrowingBiFunction<Constructor<?>, Object[], Object, Throwable>> constructorInvokers;
	private Collection<ThrowingFunction<Class<?>, Constructor<?>[], Throwable>> constructorRetrievers;
	private Collection<ThrowingBiFunction<MethodHandles.Lookup, Class<?>, MethodHandles.Lookup, Throwable>> consulterRetrievers;
	private Collection<ThrowingFunction<Class<?>, Field[], Throwable>> fieldRetrievers;
	private Collection<ThrowingBiFunction<Object, Field, Object, Throwable>> fieldValueRetrievers;
	private Collection<ThrowingTriConsumer<Object, Field, Object, Throwable>> fieldValueSetters;
	private Collection<ThrowingTriFunction<Object, Method, Object[], Object, Throwable>> methodInvokers;

	private Collection<ThrowingFunction<Class<?>, Method[], Throwable>> methodRetrievers;

	private Facade() {
		fieldRetrievers = new ArrayList<>();
		methodRetrievers = new ArrayList<>();
		constructorRetrievers = new ArrayList<>();
		accessibleSetters = new ArrayList<>();
		fieldValueRetrievers = new ArrayList<>();
		fieldValueSetters = new ArrayList<>();
		methodInvokers = new ArrayList<>();
		constructorInvokers = new ArrayList<>();
		consulterRetrievers = new ArrayList<>();
		init(driver != null);
	}

	private void init(boolean driverEnabled) {
		fieldRetrievers.clear();
		methodRetrievers.clear();
		constructorRetrievers.clear();
		accessibleSetters.clear();
		fieldValueRetrievers.clear();
		fieldValueSetters.clear();
		methodInvokers.clear();
		constructorInvokers.clear();
		consulterRetrievers.clear();
		if (driver != null) {
			fieldRetrievers.add(new ThrowingFunction<Class<?>, Field[], Throwable>() {
				@Override
				public Field[] apply(final Class<?> clazz) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).getDeclaredFields(clazz);
				}
			}
			);
			methodRetrievers.add(new ThrowingFunction<Class<?>, Method[], Throwable>() {
				@Override
				public Method[] apply(final Class<?> clazz) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).getDeclaredMethods(clazz);
				}
			}
			);
			constructorRetrievers.add(new ThrowingFunction<Class<?>, Constructor<?>[], Throwable>() {
				@Override
				public Constructor<?>[] apply(final Class<?> clazz) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).getDeclaredConstructors(clazz);
				}
			}
			);
			accessibleSetters.add(new ThrowingBiConsumer<AccessibleObject, Boolean, Throwable>() {
				@Override
				public void accept(final AccessibleObject accessibleObject, final Boolean flag) throws Throwable {
					((io.github.toolfactory.jvm.Driver)driver).setAccessible(accessibleObject, flag);
				}
			}
			);
			fieldValueRetrievers.add(new ThrowingBiFunction<Object, Field, Object, Throwable>() {
				@Override
				public Object apply(final Object target, final Field field) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).getFieldValue(target, field);
				}
			}
			);
			fieldValueSetters.add(new ThrowingTriConsumer<Object, Field, Object, Throwable>() {
				@Override
				public void accept(final Object target, final Field field, final Object value) throws Throwable {
					((io.github.toolfactory.jvm.Driver)driver).setFieldValue(target, field, value);
				}
			}
			);
			methodInvokers.add(new ThrowingTriFunction<Object, Method, Object[], Object, Throwable>() {
				@Override
				public Object apply(final Object target, final Method method, final Object[] parameters) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).invoke(target, method, parameters);
				}
			}
			);
			constructorInvokers.add(new ThrowingBiFunction<Constructor<?>, Object[], Object, Throwable>() {
				@Override
				public Object apply(final Constructor<?> constructor, final Object[] parameters) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).newInstance(constructor, parameters);
				}
			}
			);
			consulterRetrievers.add(new ThrowingBiFunction<Lookup, Class<?>, Lookup, Throwable>() {
				@Override
				public Lookup apply(final Lookup lookup, final Class<?> clazz) throws Throwable {
					return ((io.github.toolfactory.jvm.Driver)driver).getConsulter(clazz);
				}
			}
			);
		}
		fieldRetrievers.add(new ThrowingFunction<Class<?>, Field[], Throwable>() {
			@Override
			public Field[] apply(final Class<?> clazz) throws Throwable {
				return clazz.getDeclaredFields();
			}
		}
		);
		methodRetrievers.add(new ThrowingFunction<Class<?>, Method[], Throwable>() {
			@Override
			public Method[] apply(final Class<?> clazz) throws Throwable {
				return clazz.getDeclaredMethods();
			}
		}
		);
		constructorRetrievers.add(new ThrowingFunction<Class<?>, Constructor<?>[], Throwable>() {
			@Override
			public Constructor<?>[] apply(final Class<?> clazz) throws Throwable {
				return clazz.getDeclaredConstructors();
			}
		}
		);
		accessibleSetters.add(new ThrowingBiConsumer<AccessibleObject, Boolean, Throwable>() {
			@Override
			public void accept(final AccessibleObject accessibleObject, final Boolean flag) throws Throwable {
				accessibleObject.setAccessible(flag);
			}
		}
		);
		fieldValueRetrievers.add(new ThrowingBiFunction<Object, Field, Object, Throwable>() {
			@Override
			public Object apply(final Object target, final Field field) throws Throwable {
				return field.get(target);
			}
		}
		);
		fieldValueRetrievers.add(new ThrowingBiFunction<Object, Field, Object, Throwable>() {
			@Override
			public Object apply(final Object target, final Field field) throws Throwable {
				return setAccessible(field, true).get(target);
			}
		}
		);
		fieldValueSetters.add(new ThrowingTriConsumer<Object, Field, Object, Throwable>() {
			@Override
			public void accept(final Object target, final Field field, final Object value) throws Throwable {
				field.set(target, value);
			}
		}
		);
		fieldValueSetters.add(new ThrowingTriConsumer<Object, Field, Object, Throwable>() {
			@Override
			public void accept(final Object target, final Field field, final Object value) throws Throwable {
				setAccessible(field, true).set(target, value);
			}
		}
		);
		methodInvokers.add(new ThrowingTriFunction<Object, Method, Object[], Object, Throwable>() {
			@Override
			public Object apply(final Object target, final Method method, final Object[] parameters) throws Throwable {
				return method.invoke(target, parameters);
			}
		}
		);
		methodInvokers.add(new ThrowingTriFunction<Object, Method, Object[], Object, Throwable>() {
			@Override
			public Object apply(final Object target, final Method method, final Object[] parameters) throws Throwable {
				return setAccessible(method, true).invoke(target, parameters);
			}
		}
		);
		constructorInvokers.add(new ThrowingBiFunction<Constructor<?>, Object[], Object, Throwable>() {
			@Override
			public Object apply(final Constructor<?> constructor, final Object[] parameters) throws Throwable {
				return constructor.newInstance(parameters);
			}
		}
		);
		constructorInvokers.add(new ThrowingBiFunction<Constructor<?>, Object[], Object, Throwable>() {
			@Override
			public Object apply(final Constructor<?> constructor, final Object[] parameters) throws Throwable {
				return setAccessible(constructor, true).newInstance(parameters);
			}
		}
		);
		consulterRetrievers.add(new ThrowingBiFunction<Lookup, Class<?>, Lookup, Throwable>() {
			@Override
			public Lookup apply(final Lookup consulter, final Class<?> clazz) throws Throwable {
				return MethodHandles.lookup();
			}
		}
		);
		consulterRetrievers.add(new ThrowingBiFunction<Lookup, Class<?>, Lookup, Throwable>() {
			@Override
			public Lookup apply(final Lookup consulter, final Class<?> clazz) throws Throwable {
				return privateLookupIn.apply(consulter, clazz);
			}
		}
		);
	}

	/**
	 * Returns the JVM driver of ToolFactory.
	 *
	 * @param <D> the type of the driver, that is {@code io.github.toolfactory.jvm.Driver}
	 * @return the driver, or {@code null} if it has not been created
	 */
	public <D> D getDriver() {
		return (D)driver;
	}

	/**
	 * Rebuilds the operations without the JVM driver: in this version, however, the operations use the JVM driver
	 * whenever it has been created, so this method has no effect. To use only the reflection API, call
	 * {@link Configuration#disableDriver()} before the class {@link Facade} is initialized.
	 *
	 * @return this object
	 */
	public Facade disableDriver() {
		init(false);
		return this;
	}

	/**
	 * Makes the operations use the JVM driver first, creating it if needed. If the driver cannot be created, this
	 * method throws the exception of its creation.
	 *
	 * @return this object
	 */
	public Facade enableDriver() {
		if (driver == null) {
			driver = io.github.toolfactory.jvm.Driver.Factory.getNewDynamic();
		}
		init(true);
		return this;
	}

	/**
	 * Clears the caches of the library, which hold the members and the method handles found.
	 *
	 * @return this object
	 */
	public Facade clearCache() {
		Cache.INSTANCE.clear(true);
		return this;
	}

	/**
	 * Runs a function with a lookup that has full access to a class. The lookups are retrieved, in order, through the
	 * JVM driver, when it is enabled, through {@link MethodHandles#lookup()} called by this class and through
	 * {@code MethodHandles.privateLookupIn}: the function is run with each of them until it succeeds and, if it fails
	 * with all of them, this method throws the exception of the last attempt, even though it does not declare it.
	 *
	 * @param <R> the type of the result
	 * @param cls the class
	 * @param executor the function, which receives the lookup
	 * @return the lookup with which the function succeeded, mapped to the result of the function
	 */
	public <R> Map.Entry<MethodHandles.Lookup, R> executeWithConsulter(final Class<?> cls, final ThrowingFunction<MethodHandles.Lookup, R, ? extends Throwable> executor) {
		Throwable exception = null;
		MethodHandles.Lookup consulter = null;
		for (final ThrowingBiFunction<Lookup, Class<?>, Lookup, Throwable> consulterRetriever : consulterRetrievers) {
			try {
				return new AbstractMap.SimpleEntry<>(
					consulter = consulterRetriever.apply(consulter, cls),
					executor.apply(consulter)
				);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Returns the constructors declared by a class, retrieved through the JVM driver, when it is enabled, or through
	 * the reflection API.
	 *
	 * @param <T> the type of the class
	 * @param clazz the class
	 * @return the constructors
	 */
	public <T> Constructor<T>[] getDeclaredConstructors(final Class<T> clazz) {
		Throwable exception = null;
		for (final ThrowingFunction<Class<?>, Constructor<?>[], Throwable> constructorRetriever : constructorRetrievers) {
			try {
				return (Constructor<T>[])constructorRetriever.apply(clazz);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Returns the fields declared by a class, retrieved through the JVM driver, when it is enabled, which also returns
	 * the fields that the reflection API filters out, or through the reflection API.
	 *
	 * @param clazz the class
	 * @return the fields
	 */
	public Field[] getDeclaredFields(final Class<?> clazz) {
		Throwable exception = null;
		for (final ThrowingFunction<Class<?>, Field[], Throwable> fieldRetriever : fieldRetrievers) {
			try {
				return fieldRetriever.apply(clazz);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Returns the methods declared by a class, retrieved through the JVM driver, when it is enabled, which also returns
	 * the methods that the reflection API filters out, or through the reflection API.
	 *
	 * @param clazz the class
	 * @return the methods
	 */
	public Method[] getDeclaredMethods(final Class<?> clazz) {
		Throwable exception = null;
		for (final ThrowingFunction<Class<?>, Method[], Throwable> methodRetriever : methodRetrievers) {
			try {
				return methodRetriever.apply(clazz);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Returns the value of a field of an object, read through the JVM driver, when it is enabled, or through the
	 * reflection API, making the field accessible if needed.
	 *
	 * @param <T> the type of the value
	 * @param target the object, or {@code null} for a static field
	 * @param field the field
	 * @return the value of the field
	 */
	public <T> T getFieldValue(final Object target, final Field field) {
		Throwable exception = null;
		for (final ThrowingBiFunction<Object, Field, Object, Throwable> fieldValueRetriever : fieldValueRetrievers) {
			try {
				return (T)fieldValueRetriever.apply(target, field);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Invokes a method through the JVM driver, when it is enabled, or through the reflection API, making the method
	 * accessible if needed. A {@code null} array of arguments is passed as an array with a single {@code null} element.
	 *
	 * @param <T> the type of the result
	 * @param target the object, or {@code null} for a static method
	 * @param method the method
	 * @param params the arguments
	 * @return the value returned by the method
	 */
	public <T> T invoke(final Object target, final Method method, Object[] params) {
		if (params == null) {
			params = new Object[] {null};
		}
		Throwable exception = null;
		for (final ThrowingTriFunction<Object, Method, Object[], Object, Throwable> methodInvoker : methodInvokers) {
			try {
				return (T)methodInvoker.apply(target, method, params);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Creates an object through a constructor, invoked through the JVM driver, when it is enabled, or through the
	 * reflection API, making the constructor accessible if needed. A {@code null} array of arguments is passed as an
	 * array with a single {@code null} element.
	 *
	 * @param <T> the type of the object
	 * @param constructor the constructor
	 * @param parameters the arguments
	 * @return the new object
	 */
	public <T> T newInstance(final Constructor<T> constructor, Object... parameters) {
		if (parameters == null) {
			parameters = new Object[] {null};
		}
		Throwable exception = null;
		for (final ThrowingBiFunction<Constructor<?>, Object[], Object, Throwable> constructorInvoker : constructorInvokers) {
			try {
				return (T)constructorInvoker.apply(constructor, parameters);
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Sets the accessible flag of a field, a method or a constructor through the JVM driver, when it is enabled, which
	 * also works when the module system would not allow it, or through the reflection API.
	 *
	 * @param <A> the type of the member
	 * @param accessibleObject the member
	 * @param flag the value of the flag
	 * @return the member
	 */
	public <A extends AccessibleObject> A setAccessible(final A accessibleObject, final boolean flag) {
		Throwable exception = null;
		for (final ThrowingBiConsumer<AccessibleObject, Boolean, Throwable> accessibleSetter : accessibleSetters) {
			try {
				accessibleSetter.accept(accessibleObject, flag);
				return accessibleObject;
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		return Throwables.INSTANCE.throwException(exception);
	}

	/**
	 * Sets the value of a field of an object through the JVM driver, when it is enabled, which also works on the final
	 * fields, or through the reflection API, making the field accessible if needed.
	 *
	 * @param target the object, or {@code null} for a static field
	 * @param field the field
	 * @param value the value
	 */
	public void setFieldValue(final Object target, final Field field, final Object value) {
		Throwable exception = null;
		for (final ThrowingTriConsumer<Object, Field, Object, Throwable> fieldValueSetter : fieldValueSetters) {
			try {
				fieldValueSetter.accept(target, field, value);
				return;
			} catch (final Throwable exc) {
				exception = exc;
			}
		}
		Throwables.INSTANCE.throwException(exception);
	}

}
