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
import java.lang.reflect.AccessibleObject;
import java.lang.reflect.Array;
import java.lang.reflect.Executable;
import java.lang.reflect.Member;
import java.lang.reflect.Parameter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.burningwave.Classes;
import org.burningwave.Throwables;
import org.burningwave.TriFunction;

/**
 * Finds the members of a class, filtered through a {@link MemberCriteria}, in the class and, depending on the criteria,
 * in its interfaces and superclasses. The members declared by each class are retrieved through {@link Facade}, so
 * through the JVM driver when it is enabled, which also returns the members that the reflection API filters out. It is
 * also the base of {@link Fields}, {@link Methods} and {@link Constructors}.
 */
@SuppressWarnings("unchecked")
public class Members {
	/**
	 * The instance of this class.
	 */
	public static final Members INSTANCE;
	static final String ALL_FOR_CLASS = "all for class";

	static {
		INSTANCE = new Members();
	}

	private Members() {}

	/**
	 * Returns all the members that match a criteria: first the ones of the class, then the ones of its interfaces and
	 * of its superclasses, up to the class where the criteria stops the scan. If the criteria has a result predicate
	 * that the members found do not pass, the result is empty.
	 *
	 * @param <M> the type of the members
	 * @param criteria the member criteria
	 * @param classFrom the class where the search starts
	 * @return the members found
	 */
	public <M extends Member> Collection<M> findAll(MemberCriteria<M, ?, ?> criteria, Class<?> classFrom) {
		Collection<M> result = findAll(
			classFrom,
			classFrom,
			criteria.getScanUpToPredicate(),
			criteria.getMembersSupplier(),
			criteria.getPredicateOrTruePredicateIfPredicateIsNull(),
			new HashSet<>(),
			new LinkedHashSet<>()
		);
		Predicate<Collection<M>> resultPredicate = criteria.getResultPredicate();
		return resultPredicate == null?
				result :
				resultPredicate.test(result)?
					result :
					new LinkedHashSet<>();
	}

	/**
	 * Returns the first member that matches a criteria, in the order of {@link #findAll(MemberCriteria, Class)}.
	 *
	 * @param <M> the type of the member
	 * @param criteria the member criteria
	 * @param classFrom the class where the search starts
	 * @return the member, or {@code null} if no member matches
	 */
	public <M extends Member> M findFirst(MemberCriteria<M, ?, ?> criteria, Class<?> classFrom) {
		Predicate<Collection<M>> resultPredicate = criteria.getResultPredicate();
		if (resultPredicate == null) {
			return findFirst(
				classFrom,
				classFrom,
				criteria.getScanUpToPredicate(),
				criteria.getMembersSupplier(),
				criteria.getPredicateOrTruePredicateIfPredicateIsNull(),
				new HashSet<>()
			);
		} else {
			Collection<M> result = findAll(
				classFrom,
				classFrom,
				criteria.getScanUpToPredicate(),
				criteria.getMembersSupplier(),
				criteria.getPredicateOrTruePredicateIfPredicateIsNull(),
				new HashSet<>(),
				new LinkedHashSet<>()
			);
			return resultPredicate.test(result) ?
				result.stream().findFirst().orElseGet(() -> null) :
				null;
		}
	}

	/**
	 * Returns the only member that matches a criteria. If more than one member matches, this method throws an
	 * {@link Exception}, even though it does not declare it.
	 *
	 * @param <M> the type of the member
	 * @param criteria the member criteria
	 * @param classFrom the class where the search starts
	 * @return the member, or {@code null} if no member matches
	 */
	public <M extends Member> M findOne(MemberCriteria<M, ?, ?> criteria, Class<?> classFrom) {
		Collection<M> members = findAll(criteria, classFrom);
		if (members.size() > 1) {
			Throwables.INSTANCE.throwException("More than one member found for class {}", classFrom.getName());
		}
		return members.stream().findFirst().orElse(null);
	}

	/**
	 * Tells whether at least one member matches a criteria.
	 *
	 * @param <M> the type of the members
	 * @param criteria the member criteria
	 * @param classFrom the class where the search starts
	 * @return {@code true} if a member matches
	 */
	public <M extends Member> boolean match(MemberCriteria<M, ?, ?> criteria, Class<?> classFrom) {
		return findFirst(criteria, classFrom) != null;
	}

	private <M extends Member> Collection<M> findAll(
		Class<?> initialClsFrom,
		Class<?> currentScannedClass,
		BiPredicate<Class<?>, Class<?>> clsPredicate,
		BiFunction<Class<?>, Class<?>, M[]> memberSupplier,
		Predicate<M> predicate,
		Set<Class<?>> visitedInterfaces,
		Collection<M> collection
	) {
		for (M member : memberSupplier.apply(initialClsFrom, currentScannedClass)) {
			if (predicate.test(member)) {
				collection.add(member);
			}
		}
		for (Class<?> interf : currentScannedClass.getInterfaces()) {
			if (!visitedInterfaces.add(interf)) {
				continue;
			}
			collection = findAll((Class<?>) initialClsFrom, interf, clsPredicate, memberSupplier, predicate, visitedInterfaces, collection);
			if (!(collection instanceof Set)) {
				return collection;
			}
			if (clsPredicate.test(initialClsFrom, currentScannedClass)) {
				return Collections.unmodifiableCollection(collection);
			}
		}
		Class<?> superClass = currentScannedClass.getSuperclass();
		if (!(collection instanceof Set) || ((superClass = currentScannedClass.getSuperclass()) == null && currentScannedClass.isInterface())) {
			return collection;
		}
		if (superClass == null || clsPredicate.test(initialClsFrom, currentScannedClass)) {
			return Collections.unmodifiableCollection(collection);
		}
		return findAll(
			initialClsFrom,
			superClass,
			clsPredicate,
			memberSupplier,
			predicate,
			visitedInterfaces,
			collection
		);
	}

	private <M extends Member> M findFirst(
		Class<?> initialClsFrom,
		Class<?> currentScannedClass,
		BiPredicate<Class<?>, Class<?>> clsPredicate,
		BiFunction<Class<?>, Class<?>, M[]>
		memberSupplier, Predicate<M> predicate,
		Set<Class<?>> visitedInterfaces
	) {
		for (M member : memberSupplier.apply(initialClsFrom, currentScannedClass)) {
			if (predicate.test(member)) {
				return member;
			}
		}
		for (Class<?> interf : currentScannedClass.getInterfaces()) {
			if (!visitedInterfaces.add(interf)) {
				continue;
			}
			M member = findFirst(initialClsFrom, interf, clsPredicate, memberSupplier, predicate, visitedInterfaces);
			if (member != null || clsPredicate.test(initialClsFrom, currentScannedClass)) {
				return member;
			}
		}
		return
			(clsPredicate.test(initialClsFrom, currentScannedClass) || currentScannedClass.getSuperclass() == null) ?
				null :
				findFirst(initialClsFrom, currentScannedClass.getSuperclass(), clsPredicate, memberSupplier, predicate, visitedInterfaces);
	}

	/**
	 * The base class of the classes that handle a kind of members, such as {@link Fields}.
	 *
	 * @param <M> the type of the members
	 * @param <C> the type of the member criteria
	 */
	public static abstract class Handler<M extends Member, C extends MemberCriteria<M, C, ?>> {

		/**
		 * The base class of the classes that handle methods and constructors: it also finds their method handles.
		 *
		 * @param <E> the type of the executables
		 * @param <C> the type of the criteria
		 */
		public static abstract class OfExecutable<E extends Executable, C extends ExecutableMemberCriteria<E, C, ?>> extends Members.Handler<E, C> {

			OfExecutable() {}

			/**
			 * Returns the method handles of all the members that match a criteria.
			 *
			 * @param criteria the criteria
			 * @param clsFrom the class where the search starts
			 * @return the method handles
			 */
			public Collection<MethodHandle> findAllDirectHandle(C criteria, Class<?> clsFrom) {
				return findAll(
					criteria, clsFrom
				).stream().map(this::findDirectHandle).collect(Collectors.toSet());
			}

			/**
			 * Returns a method handle for a method or a constructor, found through a lookup with full access to its
			 * class, see {@link Facade#executeWithConsulter(Class, org.burningwave.ThrowingFunction)}, so that it can
			 * be invoked even if it is not accessible. The method handle of an instance method invokes that very
			 * method, even if a subclass overrides it. The method handles are cached.
			 *
			 * @param executable the method or the constructor
			 * @return the method handle
			 */
			public MethodHandle findDirectHandle(E executable) {
				return findDirectHandleBox(executable).getHandler();
			}

			/**
			 * Returns the method handle of the first member that matches a criteria.
			 *
			 * @param criteria the criteria
			 * @param clsFrom the class where the search starts
			 * @return the method handle, or {@code null} if no member matches
			 */
			public MethodHandle findFirstDirectHandle(C criteria, Class<?> clsFrom) {
				return Optional.ofNullable(findFirst(criteria, clsFrom)).map(this::findDirectHandle).orElseGet(() -> null);
			}


			/**
			 * Returns the method handle of the only member that matches a criteria: if more than one member matches,
			 * this method throws an {@link Exception}, even though it does not declare it.
			 *
			 * @param criteria the criteria
			 * @param clsFrom the class where the search starts
			 * @return the method handle, or {@code null} if no member matches
			 */
			public MethodHandle findOneDirectHandle(C criteria, Class<?> clsFrom) {
				return Optional.ofNullable(findOne(criteria, clsFrom)).map(this::findDirectHandle).orElseGet(() -> null);
			}

			Members.Handler.OfExecutable.Box<E> findDirectHandleBox(E executable) {
				Class<?> targetClass = executable.getDeclaringClass();
				String cacheKey = getCacheKey(targetClass, "equals " + retrieveNameForCaching(executable), executable.getParameterTypes());
				return findDirectHandleBox(executable, cacheKey);
			}

			Members.Handler.OfExecutable.Box<E> checkAndGetExecutableBox(Members.Handler.OfExecutable.Box<E> executableBox) {
				if (executableBox.getHandler() != null) {
					return executableBox;
				}
				return Throwables.INSTANCE.throwException(executableBox.getException());
			}

			Members.Handler.OfExecutable.Box<E> findDirectHandleBox(E executable, String cacheKey) {
				return checkAndGetExecutableBox(
					(Members.Handler.OfExecutable.Box<E>)Cache.INSTANCE.uniqueKeyForExecutableAndMethodHandle.getOrUploadIfAbsent(
						cacheKey, () -> {
							Class<?> methodDeclaringClass = executable.getDeclaringClass();
							Collection<Members.Handler.OfExecutable.Box<E>> executableBoxes = new ArrayList<>();
							try {
								return (Members.Handler.OfExecutable.Box<E>)Facade.INSTANCE.executeWithConsulter(
									methodDeclaringClass,
									consulter -> {
										Throwable exception = null;
										MethodHandle methodHandle = null;
										try {
											methodHandle = retrieveMethodHandle(consulter, executable);
										} catch (Throwable exc) {
											exception = exc;
										}
										Members.Handler.OfExecutable.Box<E> executableBox = new Members.Handler.OfExecutable.Box<>(consulter,
											executable,
											methodHandle,
											exception
										);
										executableBoxes.add(
											executableBox
										);
										if (exception != null) {
											throw exception;
										}
										return executableBox;
									}
								).getValue();
							} catch (Throwable exc) {
								return executableBoxes.iterator().next();
							}
						}
					)
				);
			}

			Object[] getArgumentArray(
				E member,
				TriFunction<E, Supplier<List<Object>>, Object[], List<Object>> argumentListSupplier,
				Supplier<List<Object>> listSupplier,
				Object... arguments
			) {
				List<Object> argumentList = argumentListSupplier.apply(member, listSupplier, arguments);
				return argumentList.toArray(new Object[argumentList.size()]);
			}

			List<Object> getArgumentListWithArrayForVarArgs(E member, Supplier<List<Object>> argumentListSupplier, Object... arguments) {
				Parameter[] parameters = member.getParameters();
				List<Object> argumentList = argumentListSupplier.get();
				if (arguments != null) {
					if (parameters.length > 0 && parameters[parameters.length - 1].isVarArgs()) {
						for (int i = 0; i < arguments.length && i < parameters.length - 1; i++) {
							argumentList.add(arguments[i]);
						}
						Parameter lastParameter = parameters[parameters.length -1];
						if (arguments.length == parameters.length) {
							Object lastArgument = arguments[arguments.length -1];
							if (lastArgument != null &&
								lastArgument.getClass().isArray() &&
								lastArgument.getClass().equals(lastParameter.getType())) {
								argumentList.add(lastArgument);
							} else {
								Object array = Array.newInstance(lastParameter.getType().getComponentType(), 1);
								Array.set(array, 0, lastArgument);
								argumentList.add(array);
							}
						} else if (arguments.length > parameters.length) {
							Object array = Array.newInstance(lastParameter.getType().getComponentType(), arguments.length - (parameters.length - 1));
							for (int i = parameters.length - 1, j = 0; i < arguments.length; i++, j++) {
								Array.set(array, j, arguments[i]);
							}
							argumentList.add(array);
						} else if (arguments.length < parameters.length) {
							argumentList.add(Array.newInstance(lastParameter.getType().getComponentType(),0));
						}
					} else if (arguments.length > 0) {
						for (Object argument : arguments) {
							argumentList.add(argument);
						}
					}
				} else {
					argumentList.add(null);
				}
				return argumentList;
			}

			List<Object> getFlatArgumentList(E member, Supplier<List<Object>> argumentListSupplier, Object... arguments) {
				Parameter[] parameters = member.getParameters();
				List<Object> argumentList = argumentListSupplier.get();
				if (arguments != null) {
					if (parameters.length > 0 && parameters[parameters.length - 1].isVarArgs()) {
						for (int i = 0; i < arguments.length && i < parameters.length - 1; i++) {
							argumentList.add(arguments[i]);
						}
						if (arguments.length == parameters.length) {
							Parameter lastParameter = parameters[parameters.length -1];
							Object lastArgument = arguments[arguments.length -1];
							if (lastArgument != null &&
								lastArgument.getClass().isArray() &&
								lastArgument.getClass().equals(lastParameter.getType())) {
								for (int i = 0; i < Array.getLength(lastArgument); i++) {
									argumentList.add(Array.get(lastArgument, i));
								}
							} else {
								argumentList.add(lastArgument);
							}
						} else if (arguments.length > parameters.length) {
							for (int i = parameters.length - 1; i < arguments.length; i++) {
								argumentList.add(arguments[i]);
							}
						} else if (arguments.length < parameters.length) {
							argumentList.add(null);
						}
					} else if (arguments.length > 0) {
						for (Object argument : arguments) {
							argumentList.add(argument);
						}
					}
				} else {
					argumentList.add(null);
				}
				return argumentList;
			}

			abstract MethodHandle retrieveMethodHandle(MethodHandles.Lookup consulter, E executable) throws NoSuchMethodException, IllegalAccessException;

			abstract String retrieveNameForCaching(E executable);

			static Class<?>[] retrieveParameterTypes(Executable member, List<Class<?>> argumentsClassesAsList) {
				Parameter[] memberParameter = member.getParameters();
				Class<?>[] memberParameterTypes = member.getParameterTypes();
				if (memberParameter.length > 0 && memberParameter[memberParameter.length - 1].isVarArgs()) {
					Class<?> varArgsType =
						argumentsClassesAsList.size() > 0 &&
						argumentsClassesAsList.get(argumentsClassesAsList.size()-1) != null &&
						argumentsClassesAsList.get(argumentsClassesAsList.size()-1).isArray()?
						memberParameter[memberParameter.length - 1].getType():
						memberParameter[memberParameter.length - 1].getType().getComponentType();
					if (memberParameter.length == 1) {
						memberParameterTypes = new Class<?>[argumentsClassesAsList.size()];
						for (int j = 0; j < memberParameterTypes.length; j++) {
							memberParameterTypes[j] = varArgsType;
						}
					} else if (memberParameter.length - 1 <= argumentsClassesAsList.size()) {
						memberParameterTypes = new Class<?>[argumentsClassesAsList.size()];
						for (int j = 0; j < memberParameterTypes.length; j++) {
							if (j < (memberParameter.length - 1)) {
								memberParameterTypes[j] = memberParameter[j].getType();
							} else {
								memberParameterTypes[j] = varArgsType;
							}
						}
					}
				}
				return memberParameterTypes;
			}

			Collection<E> searchForExactMatch(Collection<E> members, Class<?>... arguments) {
				List<Class<?>> argumentsClassesAsList = Arrays.asList(arguments);
				//Collection<E> membersThatMatch = new LinkedHashSet<>();
				Collection<E> membersThatMatch = new TreeSet<>(new Comparator<E>() {
					@Override
					public int compare(E executableOne, E executableTwo) {
						Parameter[] executableOneParameters = executableOne.getParameters();
						Parameter[] executableTwoParameters = executableTwo.getParameters();
						if (executableOneParameters.length == argumentsClassesAsList.size()) {
							if (executableTwoParameters.length == argumentsClassesAsList.size()) {
								if (executableOneParameters.length > 0 && executableOneParameters[executableOneParameters.length - 1].isVarArgs()) {
									if (executableTwoParameters.length > 0 && executableTwoParameters[executableTwoParameters.length - 1].isVarArgs()) {
										return 0;
									}
									return 1;
								} else if (executableTwoParameters.length > 0 && executableTwoParameters[executableTwoParameters.length - 1].isVarArgs()) {
									return -1;
								} else {
									return 0;
								}
							}
							return -1;
						} else if (executableTwoParameters.length == argumentsClassesAsList.size()) {
							return 1;
						}
						return 0;
					}

				});

				for (E executable : members) {
					Class<?>[] parameterTypes = retrieveParameterTypes(executable, argumentsClassesAsList);
					boolean exactMatch = true;
					for (int i = 0; i < parameterTypes.length; i++) {
						if (argumentsClassesAsList.get(i) != null &&
							!Classes.INSTANCE.getClassOrWrapper(argumentsClassesAsList.get(i)).equals(Classes.INSTANCE.getClassOrWrapper(parameterTypes[i]))
						) {
							exactMatch = false;
						}
					}
					if (exactMatch) {
						membersThatMatch.add(executable);
					}
				}
				return membersThatMatch;
			}

			/**
			 * A method or a constructor together with its method handle, with the lookup that found it and with the
			 * exception thrown if the method handle could not be found.
			 *
			 * @param <E> the type of the executable
			 */
			public static class Box<E extends Member> {
				MethodHandles.Lookup consulter;
				E executable;
				MethodHandle handler;
				Throwable exception;

				Box(final MethodHandles.Lookup consulter, final E executable, final MethodHandle handler, final Throwable exception) {
					super();
					this.consulter = consulter;
					this.executable = executable;
					this.handler = handler;
					this.exception = exception;
				}

				/**
				 * Returns the lookup used to find the method handle.
				 *
				 * @return the lookup
				 */
				public MethodHandles.Lookup getConsulter() {
					return consulter;
				}

				/**
				 * Returns the method or the constructor.
				 *
				 * @return the method or the constructor
				 */
				public E getExecutable() {
					return executable;
				}

				/**
				 * Returns the method handle.
				 *
				 * @return the method handle, or {@code null} if it could not be found
				 */
				public MethodHandle getHandler() {
					return handler;
				}

				/**
				 * Returns the exception thrown while finding the method handle.
				 *
				 * @return the exception, or {@code null} if the method handle was found
				 */
				public Throwable getException() {
					return exception;
				}

			}

		}

		/**
		 * Returns all the members that match a criteria: see {@link Members#findAll(MemberCriteria, Class)}.
		 *
		 * @param criteria the member criteria
		 * @param classFrom the class where the search starts
		 * @return the members found
		 */
		public Collection<M> findAll(C criteria, Class<?> classFrom) {
			return Members.INSTANCE.findAll(criteria, classFrom);
		}

		/**
		 * Returns all the members that match a criteria, after making them accessible through
		 * {@link #setAccessible(Member, boolean)}.
		 *
		 * @param criteria the member criteria
		 * @param targetClass the class where the search starts
		 * @return the members found
		 */
		public Collection<M> findAllAndMakeThemAccessible(
			C criteria,
			Class<?> targetClass
		) {
			return findAllAndApply(
				criteria, targetClass, (member) -> {
					setAccessible(member, true);
				}
			);
		}

		/**
		 * Returns the first member that matches a criteria: see {@link Members#findFirst(MemberCriteria, Class)}.
		 *
		 * @param criteria the member criteria
		 * @param classFrom the class where the search starts
		 * @return the member, or {@code null} if no member matches
		 */
		public M findFirst(C criteria, Class<?> classFrom) {
			return Members.INSTANCE.findFirst(criteria, classFrom);
		}

		/**
		 * Returns the only member that matches a criteria: see {@link Members#findOne(MemberCriteria, Class)}.
		 *
		 * @param criteria the member criteria
		 * @param classFrom the class where the search starts
		 * @return the member, or {@code null} if no member matches
		 */
		public M findOne(C criteria, Class<?> classFrom) {
			return Members.INSTANCE.findOne(criteria, classFrom);
		}

		/**
		 * Tells whether at least one member matches a criteria.
		 *
		 * @param criteria the member criteria
		 * @param classFrom the class where the search starts
		 * @return {@code true} if a member matches
		 */
		public boolean match(C criteria, Class<?> classFrom) {
			return Members.INSTANCE.match(criteria, classFrom);
		}

		/**
		 * Sets the accessible flag of a member through
		 * {@link Facade#setAccessible(java.lang.reflect.AccessibleObject, boolean)}, which uses the JVM driver, when it
		 * is enabled, so it works also when the module system would not allow it.
		 *
		 * @param member the member
		 * @param flag the value of the flag
		 */
		public void setAccessible(M member, boolean flag) {
			Facade.INSTANCE.setAccessible(((AccessibleObject)member), flag);
		}

		Collection<M> findAllAndApply(C criteria, Class<?> targetClass, Consumer<M>... consumers) {
			Collection<M> members = findAll(criteria, targetClass);
			Optional.ofNullable(consumers).ifPresent(cnsms ->
				members.stream().forEach(member ->
					Stream.of(cnsms).filter(consumer ->
						consumer != null
					).forEach(consumer -> {
						consumer.accept(member);
					})
				)
			);
			return members;
		}

		M findOneAndApply(C criteria, Class<?> targetClass, Consumer<M>... consumers) {
			M member = findOne(criteria, targetClass);
			Optional.ofNullable(consumers).ifPresent(cnsms ->
				Optional.ofNullable(member).ifPresent(mmb ->
					Stream.of(cnsms).filter(consumer ->
						consumer != null
					).forEach(consumer -> {
						consumer.accept(mmb);
					})
				)
			);
			return member;
		}

		String getCacheKey(Class<?> targetClass, String groupName, Class<?>... arguments) {
			if (arguments == null) {
				arguments = new Class<?>[] {null};
			}
			String argumentsKey = "";
			if (arguments != null && arguments.length > 0) {
				StringBuffer argumentsKeyStringBuffer = new StringBuffer();
				Stream.of(arguments).forEach(cls ->
					argumentsKeyStringBuffer.append("/" + Optional.ofNullable(cls).map(Class::getName).orElseGet(() ->"null"))
				);
				argumentsKey = argumentsKeyStringBuffer.toString();
			}
			String cacheKey = "/" + targetClass.getName() + "@" + targetClass.hashCode() +
				"/" + groupName +
				argumentsKey;
			return cacheKey;
		}
	}

}
