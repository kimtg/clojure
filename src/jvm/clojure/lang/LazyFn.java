/**
 *   Copyright (c) Rich Hickey. All rights reserved.
 *   The use and distribution terms for this software are covered by the
 *   Eclipse Public License 1.0 (http://opensource.org/licenses/eclipse-1.0.php)
 *   which can be found in the file epl-v10.html at the root of this distribution.
 *   By using this software in any fashion, you are agreeing to be bound by
 * 	 the terms of this license.
 *   You must not remove this notice, or any other, from this software.
 **/

package clojure.lang;

import java.io.IOException;
import java.io.NotSerializableException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;

public final class LazyFn extends AFunction {

private static final long serialVersionUID = 1L;

final String fnClassName;
final ClassLoader loader;
volatile IFn fn;

public LazyFn(String fnClassName, Class<?> ownerClass){
	this.fnClassName = fnClassName;
	this.loader = ownerClass.getClassLoader();
}

private IFn resolve(){
	IFn f = this.fn;
	if(f == null)
		{
		synchronized(this)
			{
			f = this.fn;
			if(f == null)
				{
				try
					{
					f = (IFn) Class.forName(fnClassName, true, loader).getDeclaredConstructor().newInstance();
					}
				catch(Exception e)
					{
					throw Util.sneakyThrow(e);
					}
				this.fn = f;
				}
			}
		}
	return f;
}

public Object invoke() {
	return resolve().invoke();
}

public Object invoke(Object arg1) {
	return resolve().invoke(arg1);
}

public Object invoke(Object arg1, Object arg2) {
	return resolve().invoke(arg1, arg2);
}

public Object invoke(Object arg1, Object arg2, Object arg3) {
	return resolve().invoke(arg1, arg2, arg3);
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4) {
	return resolve().invoke(arg1, arg2, arg3, arg4);
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
	return resolve().invoke(arg1, arg2, arg3, arg4, arg5);
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6) {
	return resolve().invoke(arg1, arg2, arg3, arg4, arg5, arg6);
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7) {
	return resolve().invoke(arg1, arg2, arg3, arg4, arg5, arg6, arg7);
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7, Object arg8) {
	return resolve().invoke(arg1, arg2, arg3, arg4, arg5, arg6, arg7, arg8);
}

public Object applyTo(ISeq arglist) {
	return resolve().applyTo(arglist);
}

private void readObject(ObjectInputStream in) throws IOException {
	throw new NotSerializableException();
}

private void writeObject(ObjectOutputStream oos) throws IOException {
	throw new NotSerializableException();
}

}
