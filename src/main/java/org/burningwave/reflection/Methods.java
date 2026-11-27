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
import java.lang.invoke.MethodType;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

import org.burningwave.Strings;
import org.burningwave.Throwables;
import org.burningwave.function.Consumer;
import org.burningwave.function.Function;
import org.burningwave.function.Handler;
import org.burningwave.function.Supplier;
import org.burningwave.function.ThrowingFunction;
import org.burningwave.function.ThrowingPredicate;
import org.burningwave.function.ThrowingSupplier;
import org.burningwave.function.ThrowingTriFunction;
import org.burningwave.function.ThrowingTriPredicate;

/**
 * Finds methods and invokes them, also when they are not accessible. The methods that receive a method name search it
 * in the class of the target object, then in its interfaces and superclasses, among the methods whose parameters accept
 * the arguments, and make it accessible; the found methods and their method handles are cached:
 * <pre>{@code
 * String result = Methods.INSTANCE.invoke(object, "privateMethod", "argument");
 * Integer sum = Methods.INSTANCE.invokeStatic(Calculator.class, "sum", 1, 2);
 * }</pre>
 * A method with a variable arity parameter accepts its last arguments both as an array and as separate values.
 */
@SuppressWarnings("unchecked")
public class Methods extends Members.Handler.OfExecutable<Method, MethodCriteria> {

	/**
	 * The instance of this class.
	 */
	public final static Methods INSTANCE;

	static {
		INSTANCE = new Methods();
	}

	private Methods(){}

	/**
	 * Returns all the methods of a class and of its hierarchy, made accessible. The result is cached.
	 *
	 * @param targetClass the class
	 * @return the methods
	 */
	public Collection<Method> findAllAndMakeThemAccessible(
		final Class<?> targetClass
	) {
		final String cacheKey = getCacheKey(targetClass, Members.ALL_FOR_CLASS);
		return Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(
			cacheKey, new Supplier<Collection<Method>>() {
				@Override
				public Collection<Method> get() {
					return findAllAndMakeThemAccessible(
						MethodCriteria.forEntireClassHierarchy(), targetClass
					);
				}
			}
		);
	}

	/**
	 * Returns the methods with a given name, in a class and in its hierarchy, whose parameters accept arguments of the
	 * given types, made accessible: a {@code null} type matches any parameter and, without types, the methods without
	 * parameters and the ones with only a variable arity parameter are returned. The result is cached.
	 *
	 * @param targetClass the class
	 * @param methodName the name of the methods
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the methods
	 */
	public Collection<Method> findAllByExactNameAndMakeThemAccessible(
		final Class<?> targetClass,
		final String methodName,
		final Class<?>... inputParameterTypesOrSubTypes
	) {
		return findAllByNamePredicateAndMakeThemAccessible(
			targetClass,
			"equals " + methodName,
			new ThrowingPredicate<String, Throwable>() {
				@Override
				public boolean test(final String name) throws Throwable {
					return methodName.equals(name);
				}
			},
			inputParameterTypesOrSubTypes
		);
	}

	/**
	 * Returns the methods whose name matches a regular expression, in a class and in its hierarchy, whose parameters
	 * accept arguments of the given types, made accessible: the types are handled as
	 * {@link #findAllByExactNameAndMakeThemAccessible(Class, String, Class...)} does. The result is cached.
	 *
	 * @param targetClass the class
	 * @param regEx the regular expression
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the methods
	 */
	public Collection<Method> findAllByMatchedNameAndMakeThemAccessible(
		final Class<?> targetClass,
		final String regEx,
		final Class<?>... inputParameterTypesOrSubTypes
	) {
		return findAllByNamePredicateAndMakeThemAccessible(
			targetClass, "match " + regEx,
			new ThrowingPredicate<String, Throwable>() {
				@Override
				public boolean test(final String name) throws Throwable {
					return name.matches(regEx);
				}
			},
			inputParameterTypesOrSubTypes
		);
	}

	/**
	 * Returns a method handle for the method chosen as {@link #findFirstAndMakeItAccessible(Class, String, Class...)}
	 * does. The method handle of an instance method invokes that very method, even if a subclass overrides it. If there
	 * is no such method, this method throws a {@link NoSuchMethodException}.
	 *
	 * @param targetClass the class
	 * @param methodName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method handle
	 */
	public MethodHandle findDirectHandle(final Class<?> targetClass, final String methodName, final Class<?>... inputParameterTypesOrSubTypes) {
		return findDirectHandleBox(targetClass, methodName, inputParameterTypesOrSubTypes).getHandler();
	}

	/**
	 * Returns the first method with a given name, in a class and in its hierarchy, whose parameters accept arguments of
	 * the given types, made accessible: if more methods match, the first one whose parameter types are exactly the
	 * given ones, primitive types and their wrappers being equal, is preferred.
	 *
	 * @param targetClass the class
	 * @param memberName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method, or {@code null} if no method matches
	 */
	public Method findFirstAndMakeItAccessible(final Class<?> targetClass, final String memberName, final Class<?>... inputParameterTypesOrSubTypes) {
		final Collection<Method> members = findAllByExactNameAndMakeThemAccessible(targetClass, memberName, inputParameterTypesOrSubTypes);
		if (members.size() == 1) {
			return members.iterator().next();
		} else if (members.size() > 1) {
			final Collection<Method> membersThatMatch = searchForExactMatch(members, inputParameterTypesOrSubTypes);
			if (!membersThatMatch.isEmpty()) {
				return membersThatMatch.iterator().next();
			}
			return members.iterator().next();
		}
		return null;
	}


	/**
	 * Returns the only method with a given name, in a class and in its hierarchy, whose parameters accept arguments of
	 * the given types, made accessible. If more methods match, it returns the only one whose parameter types are
	 * exactly the given ones and, if there is not just one, it throws an {@link IllegalArgumentException}.
	 *
	 * @param targetClass the class
	 * @param memberName the name of the method
	 * @param inputParameterTypesOrSubTypes the types of the arguments
	 * @return the method, or {@code null} if no method matches
	 */
	public Method findOneAndMakeItAccessible(final Class<?> targetClass, final String memberName, final Class<?>... inputParameterTypesOrSubTypes) {
		final Collection<Method> members = findAllByExactNameAndMakeThemAccessible(targetClass, memberName, inputParameterTypesOrSubTypes);
		if (members.size() == 1) {
			return members.iterator().next();
		} else if (members.size() > 1) {
			final Collection<Method> membersThatMatch = searchForExactMatch(members, inputParameterTypesOrSubTypes);
			if (membersThatMatch.size() == 1) {
				return membersThatMatch.iterator().next();
			}
			Throwables.INSTANCE.throwException(
				new IllegalArgumentException(
					Strings.INSTANCE.compile(
						"Found more than one of method named {} with argument types {} in {} hierarchy",
						memberName,
						Strings.INSTANCE.join(", ", inputParameterTypesOrSubTypes, new Function<Class<?>, String>() {
							@Override
							public String apply(final Class<?> cls) {
								return cls.getName();
							}
						}),
						targetClass.getName()
					)
				)
			);
		}
		return null;
	}

	/**
	 * Invokes a method through {@link Facade#invoke(Object, Method, Object[])}.
	 *
	 * @param <T> the type of the result
	 * @param target the object, or {@code null} for a static method
	 * @param method the method
	 * @param params the arguments
	 * @return the value returned by the method
	 */
	public <T> T invoke(final Object target, final Method method, final Object... params) {
		return Facade.INSTANCE.invoke(target, method, params);
	}

	/**
	 * Invokes a method of an object, chosen by name and by the types of the arguments as
	 * {@link #findFirstAndMakeItAccessible(Class, String, Class...)} does. The method is invoked through its method
	 * handle, see {@link #findDirectHandle(Class, String, Class...)}, and, if that fails, through
	 * {@link #invoke(Object, Method, Object...)}. If there is no such method, this method throws a
	 * {@link NoSuchMethodException}.
	 *
	 * @param <T> the type of the result
	 * @param target the object
	 * @param methodName the name of the method
	 * @param arguments the arguments
	 * @return the value returned by the method
	 */
	public <T> T invoke(final Object target, final String methodName, final Object... arguments) {
		return Handler.getFirst(
			new ThrowingSupplier<T,Throwable>() {
				@Override
				public T get() {
					return (T)invokeDirect(
						Classes.INSTANCE.retrieveFrom(target),
						target, methodName, new Supplier<List<Object>>() {
							@Override
							public List<Object> get() {
								final List<Object> argumentList = new ArrayList<>();
								argumentList.add(target);
								return argumentList;
							}
						},
						arguments != null ? arguments : null
					);
				}
			}, new ThrowingSupplier<T, Throwable>() {
				@Override
				public T get() throws Throwable {
					return invoke(
						Classes.INSTANCE.retrieveFrom(target),
						null, methodName, new ThrowingFunction<Method, T, Throwable>() {
							@Override
							public T apply(final Method method) throws Throwable {
								return invoke(
									target,
									method,
									arguments != null ?
										getArgumentArray(
											method,
											buildArgumentListSupplier(),
											buildNewListSupplier(),
											arguments
										) :
										null
								);
							}
						},
						arguments
					);
				}
			}
		);
	}

	/**
	 * Invokes a static method of a class, chosen by name and by the types of the arguments, as
	 * {@link #invoke(Object, String, Object...)} does.
	 *
	 * @param <T> the type of the result
	 * @param targetClass the class
	 * @param methodName the name of the method
	 * @param arguments the arguments
	 * @return the value returned by the method
	 */
	public 	<T> T invokeStatic(final Class<?> targetClass, final String methodName, final Object... arguments) {
		return Handler.getFirst(
			new ThrowingSupplier<T, RuntimeException>() {
				@Override
				public T get() throws RuntimeException {
					return (T)invokeDirect(
						targetClass,
						null,
						methodName,
						buildNewListSupplier(),
						arguments != null ? arguments : null
					);
				}
			},
			new ThrowingSupplier<T, RuntimeException>() {
				@Override
				public T get() throws RuntimeException {
					return invoke(
						targetClass, null, methodName, new ThrowingFunction<Method, T, Throwable>() {
							@Override
							public T apply(final Method method) throws Throwable {
								return (T)invoke(null,
									method,
									arguments != null?
										getArgumentArray(
											method,
											buildArgumentListSupplier(),
											buildNewListSupplier(),
											arguments
										) :
										null
								);
							}
						},
						arguments
					);
				}
			}
		);
	}

	private ThrowingTriFunction<Method, Supplier<List<Object>>, Object[], List<Object>, Throwable> buildArgumentListSupplier() {
		return new ThrowingTriFunction<Method, Supplier<List<Object>>, Object[], List<Object>, Throwable>() {
			@Override
			public List<Object> apply(final Method member, final Supplier<List<Object>> collector, final Object[] arguments) throws Throwable {
				return getArgumentListWithArrayForVarArgs(member, collector, arguments);
			}
		};
	}

	private Supplier<List<Object>> buildNewListSupplier() {
		return new Supplier<List<Object>>() {
			@Override
			public List<Object> get() {
				return new ArrayList<>();
			}
		};
	}

	String createGetterMethodNameByFieldPath(final String fieldPath) {
		final String methodName =
			"get" + Strings.INSTANCE.capitalizeFirstCharacter(fieldPath);
		return methodName;
	}

	String createSetterMethodNameByFieldPath(final String fieldPath) {
		final String methodName =
			"set" + Strings.INSTANCE.capitalizeFirstCharacter(fieldPath);
		return methodName;
	}

	@Override
	MethodHandle retrieveMethodHandle(final MethodHandles.Lookup consulter, final Method method) throws java.lang.NoSuchMethodException, IllegalAccessException {
		final Class<?> methodDeclaringClass = method.getDeclaringClass();
		return !Modifier.isStatic(method.getModifiers())?
			consulter.findSpecial(
				methodDeclaringClass, retrieveNameForCaching(method),
				MethodType.methodType(method.getReturnType(), method.getParameterTypes()),
				methodDeclaringClass
			):
			consulter.findStatic(
				methodDeclaringClass, retrieveNameForCaching(method),
				MethodType.methodType(method.getReturnType(), method.getParameterTypes())
			);
	}

	@Override
	String retrieveNameForCaching(final Method method) {
		return method.getName();
	}

	@Override
	Class<?>[] getParameterTypes(Member member) {
		return ((Method)member).getParameterTypes();
	}

	@Override
	boolean isVarArgs(Member member) {
		return ((Method)member).isVarArgs();
	}

	private Collection<Method> findAllByNamePredicateAndMakeThemAccessible(
		final Class<?> targetClass,
		final String cacheKeyPrefix,
		final ThrowingPredicate<String, ? extends Throwable> namePredicate,
		final Class<?>... inputParameterTypesOrSubTypes
	) {
		final String cacheKey = getCacheKey(targetClass, cacheKeyPrefix, inputParameterTypesOrSubTypes);
		return Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(cacheKey, new Supplier<Collection<Method>>() {
			@Override
			public Collection<Method> get() {
				MethodCriteria criteria = MethodCriteria.forEntireClassHierarchy()
					.name(namePredicate)
					.and().parameterTypesAreAssignableFrom(inputParameterTypesOrSubTypes);
				if ((inputParameterTypesOrSubTypes != null) && (inputParameterTypesOrSubTypes.length == 0)) {
					criteria = criteria.or(MethodCriteria.forEntireClassHierarchy().name(namePredicate).and().parameter(
						new ThrowingTriPredicate<Class<?>[], Boolean, Integer, Throwable>() {
						@Override
						public boolean test(final Class<?>[] parameters, Boolean isVarArgs, final Integer idx) {
							return (parameters.length == 1) && isVarArgs;
						}
					}));
				}
				final MethodCriteria finalCriteria = criteria;
				return Cache.INSTANCE.uniqueKeyForAllMethods.getOrUploadIfAbsent(cacheKey, new Supplier<Collection<Method>>() {
					@Override
					public Collection<Method> get() {
						return findAllAndApply(
								finalCriteria, targetClass, new Consumer<Method>() {
									@Override
									public void accept(final Method member) {
									setAccessible(member, true);
}
								}
						);
					}
				}
				);
			}
		});
	}

	private Members.Handler.OfExecutable.Box<Method> findDirectHandleBox(final Class<?> targetClass, final String methodName, final Class<?>... inputParameterTypesOrSubTypes) {
		final String cacheKey = getCacheKey(targetClass, "equals " + methodName, inputParameterTypesOrSubTypes);
		Members.Handler.OfExecutable.Box<Method> executableBox =
			(Box<Method>)Cache.INSTANCE.uniqueKeyForExecutableAndMethodHandle.get(cacheKey);
		if (executableBox == null) {
			final Method method = findFirstAndMakeItAccessible(targetClass, methodName, inputParameterTypesOrSubTypes);
			if (method == null) {
				Throwables.INSTANCE.throwException(
					new NoSuchMethodException(
						Strings.INSTANCE.compile(
							"Method {} not found in {} hierarchy", methodName, targetClass.getName()
						)
					)
				);
			}
			executableBox = findDirectHandleBox(
				method, cacheKey
			);
		}
		return executableBox;
	}

	private <T> T invoke(final Class<?> targetClass, final Object target, final String methodName, final ThrowingFunction<Method, T, Throwable> methodInvoker, final Object... arguments) {
		return Handler.get(new ThrowingSupplier<T, Throwable>() {
			@Override
			public T get() throws Throwable {
				final Method method = findFirstAndMakeItAccessible(targetClass, methodName, Classes.INSTANCE.retrieveFrom(arguments));
				if (method == null) {
					Throwables.INSTANCE.throwException(
						new NoSuchMethodException(
							Strings.INSTANCE.compile(
								"Method {} not found in {} hierarchy", methodName, targetClass.getName()
							)
						)
					);
				}
				return methodInvoker.apply(method);
			}
		});
	}

	private <T> T invokeDirect(final Class<?> targetClass, final Object target, final String methodName, final Supplier<List<Object>> listSupplier,  final Object... arguments) {
		final Class<?>[] argsType = Classes.INSTANCE.retrieveFrom(arguments != null ? arguments : null);
		final Members.Handler.OfExecutable.Box<Method> methodHandleBox = findDirectHandleBox(targetClass, methodName, argsType);
		return Handler.get(new ThrowingSupplier<T, Throwable>() {
			@Override
			public T get() throws Throwable {
					final Method method = methodHandleBox.getExecutable();
					final List<Object> argumentList = getFlatArgumentList(method, listSupplier, arguments != null ? arguments : null);
					return (T)methodHandleBox.getHandler().invokeWithArguments(argumentList);
				}
		}
		);
	}

	/**
	 * Thrown when a method is not found: unlike {@link java.lang.NoSuchMethodException}, it is unchecked.
	 */
	public static class NoSuchMethodException extends RuntimeException {

		private static final long serialVersionUID = -2912826056405333039L;

		/**
		 * Creates the exception.
		 *
		 * @param message the detail message
		 */
		public NoSuchMethodException(final String message) {
			super(message);
		}

	}

}
