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

import java.util.concurrent.ConcurrentHashMap;

import org.burningwave.function.ThrowingSupplier;

/**
 * Executes code in mutual exclusion by id: each id has a {@link Mutex}, which is created when it is needed and removed
 * when no thread uses it anymore.
 */
public class Synchronizer {

	/**
	 * The instance of this class.
	 */
	public final static Synchronizer INSTANCE;

	static {
		INSTANCE = new Synchronizer();
	}


	ConcurrentHashMap<String, Mutex> mutexes;


	private Synchronizer() {
		mutexes = new ConcurrentHashMap<>();
	}

	/**
	 * Executes code while holding the mutex with an id.
	 *
	 * @param id the id of the mutex
	 * @param executable the code to execute
	 */
	public void execute(String id, Runnable executable) {
		try (Mutex mutex = getMutex(id);) {
			synchronized (mutex) {
				executable.run();
			}
		}
	}

	/**
	 * Executes code that returns a value while holding the mutex with an id. If the code throws an exception, this
	 * method throws it, even though it does not declare it.
	 *
	 * @param <T> the type of the value
	 * @param id the id of the mutex
	 * @param executable the code to execute
	 * @return the value returned by the code
	 */
	public <T> T execute(String id, ThrowingSupplier<T, ? extends Throwable> executable) {
		try (Mutex mutex = getMutex(id);) {
			synchronized (mutex) {
				try {
					return executable.get();
				} catch (Throwable exc) {
					return Throwables.INSTANCE.throwException(exc);
				}
			}
		}
	}

	/**
	 * Returns the mutex with an id, creating it if it does not exist, and counts the caller among its clients: the
	 * caller must close the mutex after using it, and the mutex is removed when its last client closes it.
	 *
	 * @param id the id of the mutex
	 * @return the mutex
	 */
	public Mutex getMutex(String id) {
		Mutex newMutex = this.new Mutex(id);
		while (true) {
			Mutex oldMutex = mutexes.putIfAbsent(id, newMutex);
	        if (oldMutex == null) {
		        return newMutex;
	        }
	        if ((++oldMutex.clientsCount > 1) && (mutexes.get(id) == oldMutex)) {
	        	return oldMutex;
        	}
        	continue;
		}
    }

	/**
	 * The lock of an id: the code is executed while holding its monitor.
	 */
	public class Mutex implements java.io.Closeable {
		int clientsCount = 1;
		String id;
		Mutex(String id) {
			this.id = id;
		}

		/**
		 * Releases the mutex for the caller: when its last client releases it, it is removed.
		 */
		@Override
		public void close() {
			if (--clientsCount < 1) {
				Synchronizer.this.mutexes.remove(id);
			}
		}
	}

}
