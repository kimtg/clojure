/**
 *   Copyright (c) Rich Hickey. All rights reserved.
 *   The use and distribution terms for this software are covered by the
 *   Eclipse Public License 1.0 (http://opensource.org/licenses/eclipse-1.0.php)
 *   which can be found in the file epl-v10.html at the root of this distribution.
 *   By using this software in any fashion, you are agreeing to be bound by
 * 	 the terms of this license.
 *   You must not remove this notice, or any other, from this software.
 **/

/* rich Jul 31, 2007 */

package clojure.lang;

import java.io.ObjectStreamException;
import java.io.Serializable;
import java.lang.invoke.SwitchPoint;
import java.util.concurrent.atomic.AtomicBoolean;


public final class Var extends ARef implements IFn, IRef, Settable, Serializable{

private static final long serialVersionUID = 8368961370796295279L;

static class TBox{

volatile Object val;
final Thread thread;

public TBox(Thread t, Object val){
	this.thread = t;
	this.val = val;
}
}

static public class Unbound extends AFn{
	final public Var v;

	public Unbound(Var v){
		this.v = v;
	}

	public String toString(){
		return "Unbound: " + v;
	}

	public Object throwArity(int n){
		throw new IllegalStateException("Attempting to call unbound fn: " + v);
	}
}

static class Frame{
	final static Frame TOP = new Frame(PersistentHashMap.EMPTY, null);
	//Var->TBox
	Associative bindings;
	//Var->val
//	Associative frameBindings;
	Frame prev;

	public Frame(Associative bindings, Frame prev){
//		this.frameBindings = frameBindings;
		this.bindings = bindings;
		this.prev = prev;
	}

    	protected Object clone() {
		return new Frame(this.bindings, null);
    	}

}

static final ThreadLocal<Frame> dvals = new ThreadLocal<Frame>(){

	protected Frame initialValue(){
		return Frame.TOP;
	}
};

static public volatile int rev = 0;

static Keyword privateKey = Keyword.intern(null, "private");
static IPersistentMap privateMeta = new PersistentArrayMap(new Object[]{privateKey, Boolean.TRUE});
static Keyword macroKey = Keyword.intern(null, "macro");
static Keyword nameKey = Keyword.intern(null, "name");
static Keyword nsKey = Keyword.intern(null, "ns");
//static Keyword tagKey = Keyword.intern(null, "tag");

static final class LazyRoot {
	final String className;
	final ClassLoader loader;
	volatile Object value;

	LazyRoot(String className, ClassLoader loader){
		this.className = className;
		this.loader = loader;
	}

	static Object instantiate(String className, ClassLoader loader){
		try
			{
			return Class.forName(className, true, loader).getDeclaredConstructor().newInstance();
			}
		catch(Exception e)
			{
			throw Util.sneakyThrow(e);
			}
	}

	Object resolve(){
		Object v = this.value;
		if(v == null)
			{
			synchronized(this)
				{
				v = this.value;
				if(v == null)
					this.value = v = instantiate(className, loader);
				}
			}
		return v;
	}
}

static final class LazyMeta {
	private static final java.util.concurrent.ConcurrentHashMap<Class<?>, java.lang.reflect.Method> META_METHODS =
			new java.util.concurrent.ConcurrentHashMap<Class<?>, java.lang.reflect.Method>();

	final String metaClassName;
	final ClassLoader loader;
	final int id;
	final boolean isPrivate;
	volatile boolean isMacro;

	LazyMeta(String metaClassName, ClassLoader loader, int id, boolean isPrivate, boolean isMacro){
		this.metaClassName = metaClassName;
		this.loader = loader;
		this.id = id;
		this.isPrivate = isPrivate;
		this.isMacro = isMacro;
	}

	IPersistentMap resolve(Symbol sym, Namespace ns){
		try
			{
			Class<?> cls = Class.forName(metaClassName, true, loader);
			java.lang.reflect.Method m = META_METHODS.get(cls);
			if(m == null)
				{
				m = cls.getMethod("meta", int.class);
				META_METHODS.put(cls, m);
				}
			IPersistentMap map = (IPersistentMap) m.invoke(null, id);
			map = map.assoc(nameKey, sym).assoc(nsKey, ns);
			if(isMacro)
				map = map.assoc(macroKey, RT.T);
			else if(map.containsKey(macroKey))
				map = map.without(macroKey);
			return map;
			}
		catch(Exception e)
			{
			throw Util.sneakyThrow(e);
			}
	}
}

static final class LazyLoadRoot {
	static final java.util.concurrent.ConcurrentHashMap<String, Thread> LOADING = new java.util.concurrent.ConcurrentHashMap<String, Thread>();
	final String scriptbase;
	final Var targetVar;
	final boolean isMacro;

	LazyLoadRoot(String scriptbase, Var targetVar, boolean isMacro){
		this.scriptbase = scriptbase;
		this.targetVar = targetVar;
		this.isMacro = isMacro;
	}

	Object resolve(){
		if(LOADING.get(scriptbase) == Thread.currentThread())
			return null;
		synchronized(RT.REQUIRE_LOCK)
			{
			if(targetVar.root == this)
				{
				if(LOADING.get(scriptbase) == Thread.currentThread())
					return null;
				LOADING.put(scriptbase, Thread.currentThread());
				try
					{
					RT.load(scriptbase);
					}
				catch(Exception e)
					{
					throw Util.sneakyThrow(e);
					}
				finally
					{
					LOADING.remove(scriptbase);
					}
				}
			}
		Object r = targetVar.root;
		if(r == this)
			throw new IllegalStateException("Lazy load of " + scriptbase + " did not bind " + targetVar);
		return r instanceof LazyRoot ? targetVar.resolveRoot((LazyRoot) r) : r;
	}
}

static final class LazyValueRoot {
	final IFn supplier;
	volatile boolean resolved = false;
	Object value;

	LazyValueRoot(IFn supplier){
		this.supplier = supplier;
	}

	Object resolve(){
		if(!resolved)
			{
			synchronized(this)
				{
				if(!resolved)
					{
					value = supplier.invoke();
					resolved = true;
					}
				}
			}
		return value;
	}
}

volatile Object root;

volatile boolean dynamic = false;
private volatile SwitchPoint switchPoint = null;
transient final AtomicBoolean threadBound;
public final Symbol sym;
public final Namespace ns;

//IPersistentMap _meta;

public SwitchPoint getSwitchPoint(){
	SwitchPoint sp = this.switchPoint;
	if(sp == null)
		{
		synchronized(this)
			{
			sp = this.switchPoint;
			if(sp == null)
				this.switchPoint = sp = new SwitchPoint();
			}
		}
	return sp;
}

private void invalidateSwitchPoint(){
	SwitchPoint sp = this.switchPoint;
	if(sp != null)
		{
		this.switchPoint = null;
		SwitchPoint.invalidateAll(new SwitchPoint[]{sp});
		}
}

public static Object getThreadBindingFrame(){
	return dvals.get();
}

public static Object cloneThreadBindingFrame(){
	return dvals.get().clone();
}

public static void resetThreadBindingFrame(Object frame){
	dvals.set((Frame) frame);
}

synchronized public Var setDynamic(){
	if(!this.dynamic)
		{
		this.dynamic = true;
		invalidateSwitchPoint();
		}
	return this;
}

synchronized public Var setDynamic(boolean b){
	if(this.dynamic != b)
		{
		this.dynamic = b;
		invalidateSwitchPoint();
		}
	return this;
}

public final boolean isDynamic(){
	return dynamic;
}

public static Var intern(Namespace ns, Symbol sym, Object root){
	return intern(ns, sym, root, true);
}

public static Var intern(Namespace ns, Symbol sym, Object root, boolean replaceRoot){
	Var dvout = ns.intern(sym);
	if(!dvout.hasRoot() || replaceRoot)
		dvout.bindRoot(root);
	return dvout;
}

public Symbol toSymbol(){
	return Symbol.create((ns == null ? null : ns.name.name), sym.name);
}

public String toString(){
	if(ns != null)
		return "#'" + ns.name + "/" + sym;
	return "#<Var: " + (sym != null ? sym.toString() : "--unnamed--") + ">";
}

public static Var find(Symbol nsQualifiedSym){
	if(nsQualifiedSym.ns == null)
		throw new IllegalArgumentException("Symbol must be namespace-qualified");
	Namespace ns = Namespace.find(Symbol.intern(nsQualifiedSym.ns));
	if(ns == null)
		throw new IllegalArgumentException("No such namespace: " + nsQualifiedSym.ns);
	return ns.findInternedVar(Symbol.intern(nsQualifiedSym.name));
}

public static Var intern(Symbol nsName, Symbol sym){
	Namespace ns = Namespace.findOrCreate(nsName);
	return intern(ns, sym);
}

public static Var internPrivate(String nsName, String sym){
	Namespace ns = Namespace.findOrCreate(Symbol.intern(nsName));
	Var ret = intern(ns, Symbol.intern(sym));
	ret.setMeta(privateMeta);
	return ret;
}

public static Var intern(Namespace ns, Symbol sym){
	return ns.intern(sym);
}


public static Var create(){
	return new Var(null, null);
}

public static Var create(Object root){
	return new Var(null, null, root);
}

private volatile boolean metaInitialized = false;
private volatile LazyMeta lazyMeta = null;

Var(Namespace ns, Symbol sym){
	this.ns = ns;
	this.sym = sym;
	this.threadBound = new AtomicBoolean(false);
	this.root = new Unbound(this);
}

Var(Namespace ns, Symbol sym, Object root){
	this(ns, sym);
	this.root = root;
	++rev;
}

public IPersistentMap meta() {
	Object r = this.root;
	if(r instanceof LazyLoadRoot)
		((LazyLoadRoot) r).resolve();
	return metaSync();
}

synchronized private IPersistentMap metaSync() {
	LazyMeta lm = this.lazyMeta;
	if(lm != null)
		{
		IPersistentMap m = lm.resolve(sym, ns);
		this.lazyMeta = null;
		return super.resetMeta(m);
		}
	if(!metaInitialized)
		{
		metaInitialized = true;
		return super.resetMeta(new PersistentArrayMap(new Object[]{nameKey, sym, nsKey, ns}));
		}
	return super.meta();
}

synchronized public IPersistentMap resetMeta(IPersistentMap m) {
	this.lazyMeta = null;
	metaInitialized = true;
	if(this.ns == RT.CLOJURE_NS)
		Namespace.invalidateCoreCache();
	return super.resetMeta(m);
}

public IPersistentMap alterMeta(IFn alter, ISeq args) {
	Object r = this.root;
	if(r instanceof LazyLoadRoot)
		((LazyLoadRoot) r).resolve();
	synchronized(this)
		{
		if(this.lazyMeta != null || !metaInitialized)
			metaSync();
		if(this.ns == RT.CLOJURE_NS)
			Namespace.invalidateCoreCache();
		return super.alterMeta(alter, args);
		}
}

public boolean isBound(){
	return hasRoot() || (threadBound.get() && dvals.get().bindings.containsKey(this));
}

final public Object get(){
	if(!threadBound.get())
		return getRawRoot();
	return deref();
}

final public Object deref(){
	TBox b = getThreadBinding();
	if(b != null)
		return b.val;
	return getRawRoot();
}

public void setValidator(IFn vf){
	if(hasRoot())
		validate(vf, getRawRoot());
	validator = vf;
}

public Object alter(IFn fn, ISeq args) {
	set(fn.applyTo(RT.cons(deref(), args)));
	return this;
}

public Object set(Object val){
	validate(getValidator(), val);
	TBox b = getThreadBinding();
	if(b != null)
		{
		if(Thread.currentThread() != b.thread)
			throw new IllegalStateException(String.format("Can't set!: %s from non-binding thread", sym));
		return (b.val = val);
		}
	throw new IllegalStateException(String.format("Can't change/establish root binding of: %s with set", sym));
}

public Object doSet(Object val)  {
    return set(val);
    }

public Object doReset(Object val)  {
    bindRoot(val);
    return val;
    }

public void setMeta(IPersistentMap m) {
    //ensure these basis keys
    resetMeta(m.assoc(nameKey, sym).assoc(nsKey, ns));
}

synchronized public void setMetaLazy(String metaClassName, Class<?> ownerClass, int id, boolean isPrivate, boolean isMacro) {
	this.lazyMeta = new LazyMeta(metaClassName, ownerClass.getClassLoader(), id, isPrivate, isMacro);
	this.metaInitialized = true;
	if(this.ns == RT.CLOJURE_NS)
		Namespace.invalidateCoreCache();
}

synchronized public void setMacro() {
	LazyMeta lm = this.lazyMeta;
	if(lm != null)
		{
		lm.isMacro = true;
		return;
		}
    alterMeta(assoc, RT.list(macroKey, RT.T));
}

public boolean isMacro(){
	Object r = this.root;
	if(r instanceof LazyLoadRoot)
		return ((LazyLoadRoot) r).isMacro;
	LazyMeta lm = this.lazyMeta;
	if(lm != null)
		return lm.isMacro;
	if(!metaInitialized)
		return false;
	IPersistentMap m = metaSync();
	return m != null && RT.booleanCast(m.valAt(macroKey));
}

//public void setExported(boolean state){
//	_meta = _meta.assoc(privateKey, state);
//}

public boolean isPublic(){
	LazyMeta lm = this.lazyMeta;
	if(lm != null)
		return !lm.isPrivate;
	if(!metaInitialized)
		return true;
	IPersistentMap m = metaSync();
	return m == null || !RT.booleanCast(m.valAt(privateKey));
}

private Object resolveRoot(LazyRoot lr){
	Object resolved = lr.resolve();
	synchronized(this)
		{
		if(this.root == lr)
			{
			this.root = resolved;
			return resolved;
			}
		Object cur = this.root;
		return cur instanceof LazyRoot ? ((LazyRoot) cur).resolve() : cur;
		}
}

private Object resolveValueRoot(LazyValueRoot lvr){
	Object resolved = lvr.resolve();
	synchronized(this)
		{
		if(this.root == lvr)
			{
			this.root = resolved;
			return resolved;
			}
		return this.root;
		}
}

final public Object getRawRoot(){
	Object r = root;
	if(r instanceof LazyRoot)
		return resolveRoot((LazyRoot) r);
	if(r instanceof LazyLoadRoot)
		return ((LazyLoadRoot) r).resolve();
	if(r instanceof LazyValueRoot)
		return resolveValueRoot((LazyValueRoot) r);
	return r;
}

public Object getTag(){
	if(!metaInitialized && this.lazyMeta == null && !(this.root instanceof LazyLoadRoot))
		return null;
	IPersistentMap m = meta();
	return m != null ? m.valAt(RT.TAG_KEY) : null;
}

public void setTag(Symbol tag) {
    alterMeta(assoc, RT.list(RT.TAG_KEY, tag));
}

final public boolean hasRoot(){
	Object r = root;
	if(r instanceof Unbound)
		return false;
	if(r instanceof LazyLoadRoot)
		return LazyLoadRoot.LOADING.get(((LazyLoadRoot) r).scriptbase) != Thread.currentThread();
	return true;
}

private void clearMacroMeta(){
	LazyMeta lm = this.lazyMeta;
	if(lm != null)
		{
		lm.isMacro = false;
		return;
		}
	if(!metaInitialized)
		return;
	IPersistentMap m = metaSync();
	if(m != null && m.containsKey(macroKey))
		resetMeta(m.without(macroKey));
}

//binding root always clears macro flag
synchronized public void bindRoot(Object root){
	validate(getValidator(), root);
	Object oldroot = this.root;
	if(getWatches().count() > 0)
		{
		if(oldroot instanceof LazyRoot)
			oldroot = ((LazyRoot) oldroot).resolve();
		else if(oldroot instanceof LazyValueRoot)
			oldroot = ((LazyValueRoot) oldroot).resolve();
		}
	this.root = root;
	++rev;
	invalidateSwitchPoint();
	clearMacroMeta();
    notifyWatches(oldroot,this.root);
}

synchronized public void bindRootLazy(String fnClassName, Class<?> ownerClass){
	ClassLoader loader = ownerClass.getClassLoader();
	if(getValidator() != null || getWatches().count() > 0)
		{
		bindRoot(LazyRoot.instantiate(fnClassName, loader));
		return;
		}
	this.root = new LazyRoot(fnClassName, loader);
	++rev;
	invalidateSwitchPoint();
	clearMacroMeta();
}

synchronized public void bindRootLazyLoad(String scriptbase, boolean isMacro){
	this.root = new LazyLoadRoot(scriptbase, this, isMacro);
	++rev;
	invalidateSwitchPoint();
}

synchronized public void bindRootLazyValue(IFn supplier){
	this.root = new LazyValueRoot(supplier);
	++rev;
	invalidateSwitchPoint();
}

synchronized void swapRoot(Object root){
	validate(getValidator(), root);
	Object oldroot = this.root;
	if(getWatches().count() > 0)
		{
		if(oldroot instanceof LazyRoot)
			oldroot = ((LazyRoot) oldroot).resolve();
		else if(oldroot instanceof LazyValueRoot)
			oldroot = ((LazyValueRoot) oldroot).resolve();
		}
	this.root = root;
	++rev;
	invalidateSwitchPoint();
    notifyWatches(oldroot,root);
}

synchronized public void unbindRoot(){
	this.root = new Unbound(this);
	++rev;
	invalidateSwitchPoint();
}

synchronized public void commuteRoot(IFn fn) {
	Object oldroot = getRawRoot();
	Object newRoot = fn.invoke(oldroot);
	validate(getValidator(), newRoot);
	this.root = newRoot;
	++rev;
	invalidateSwitchPoint();
    notifyWatches(oldroot,newRoot);
}

synchronized public Object alterRoot(IFn fn, ISeq args) {
	Object oldroot = getRawRoot();
	Object newRoot = fn.applyTo(RT.cons(oldroot, args));
	validate(getValidator(), newRoot);
	this.root = newRoot;
	++rev;
	invalidateSwitchPoint();
    notifyWatches(oldroot,newRoot);
	return newRoot;
}

public static void pushThreadBindings(Associative bindings){
	Frame f = dvals.get();
	Associative bmap = f.bindings;
	for(ISeq bs = bindings.seq(); bs != null; bs = bs.next())
		{
		IMapEntry e = (IMapEntry) bs.first();
		Var v = (Var) e.key();
		if(!v.dynamic)
			throw new IllegalStateException(String.format("Can't dynamically bind non-dynamic var: %s/%s", v.ns, v.sym));
		v.validate(v.getValidator(), e.val());
		v.threadBound.set(true);
		bmap = bmap.assoc(v, new TBox(Thread.currentThread(), e.val()));
		}
	dvals.set(new Frame(bmap, f));
}

public static void popThreadBindings(){
    Frame f = dvals.get().prev;
    if (f == null) {
        throw new IllegalStateException("Pop without matching push");
    } else if (f == Frame.TOP) {
        dvals.remove();
    } else {
        dvals.set(f);
    }
}

public static Associative getThreadBindings(){
	Frame f = dvals.get();
	IPersistentMap ret = PersistentHashMap.EMPTY;
	for(ISeq bs = f.bindings.seq(); bs != null; bs = bs.next())
		{
		IMapEntry e = (IMapEntry) bs.first();
		Var v = (Var) e.key();
		TBox b = (TBox) e.val();
		ret = ret.assoc(v, b.val);
		}
	return ret;
}

public final TBox getThreadBinding(){
	if(threadBound.get())
		{
		IMapEntry e = dvals.get().bindings.entryAt(this);
		if(e != null)
			return (TBox) e.val();
		}
	return null;
}

final public IFn fn(){
	return (IFn) deref();
}

public Object call() {
	return invoke();
}

public void run(){
        invoke();
}

public Object invoke() {
	return fn().invoke();
}

public Object invoke(Object arg1) {
    return fn().invoke(Util.ret1(arg1,arg1=null));
}

public Object invoke(Object arg1, Object arg2) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7)
		{
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13)
		{
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14)
		{
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16, Object arg17) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null),
                       Util.ret1(arg17,arg17=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16, Object arg17, Object arg18) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null),
                       Util.ret1(arg17,arg17=null),
                       Util.ret1(arg18,arg18=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16, Object arg17, Object arg18, Object arg19) {
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null),
                       Util.ret1(arg17,arg17=null),
                       Util.ret1(arg18,arg18=null),
                       Util.ret1(arg19,arg19=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16, Object arg17, Object arg18, Object arg19, Object arg20)
		{
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null),
                       Util.ret1(arg17,arg17=null),
                       Util.ret1(arg18,arg18=null),
                       Util.ret1(arg19,arg19=null),
                       Util.ret1(arg20,arg20=null));
}

public Object invoke(Object arg1, Object arg2, Object arg3, Object arg4, Object arg5, Object arg6, Object arg7,
                     Object arg8, Object arg9, Object arg10, Object arg11, Object arg12, Object arg13, Object arg14,
                     Object arg15, Object arg16, Object arg17, Object arg18, Object arg19, Object arg20,
                     Object... args)
		{
    return fn().invoke(Util.ret1(arg1,arg1=null),
                       Util.ret1(arg2,arg2=null),
                       Util.ret1(arg3,arg3=null),
                       Util.ret1(arg4,arg4=null),
                       Util.ret1(arg5,arg5=null),
                       Util.ret1(arg6,arg6=null),
                       Util.ret1(arg7,arg7=null),
                       Util.ret1(arg8,arg8=null),
                       Util.ret1(arg9,arg9=null),
                       Util.ret1(arg10,arg10=null),
                       Util.ret1(arg11,arg11=null),
                       Util.ret1(arg12,arg12=null),
                       Util.ret1(arg13,arg13=null),
                       Util.ret1(arg14,arg14=null),
                       Util.ret1(arg15,arg15=null),
                       Util.ret1(arg16,arg16=null),
                       Util.ret1(arg17,arg17=null),
                       Util.ret1(arg18,arg18=null),
                       Util.ret1(arg19,arg19=null),
                       Util.ret1(arg20,arg20=null),
                       (Object[])Util.ret1(args, args=null));
}

public Object applyTo(ISeq arglist) {
    return fn().applyTo(arglist);
}

static IFn assoc = new AFn(){
    @Override
    public Object invoke(Object m, Object k, Object v)  {
        return RT.assoc(m, k, v);
    }
};
static IFn dissoc = new AFn() {
    @Override
    public Object invoke(Object c, Object k)  {
            return RT.dissoc(c, k);
    }
};


/***
 Note - serialization only supports reconnecting the Var identity on the deserializing end
 Neither the value in the var nor any of its properties are serialized
***/

private static class Serialized implements Serializable{
    public Serialized(Symbol nsName, Symbol sym){
        this.nsName = nsName;
        this.sym = sym;
    }

    private Symbol nsName;
    private Symbol sym;

    private Object readResolve() throws ObjectStreamException{
        return intern(nsName, sym);
    }
}

private Object writeReplace() throws ObjectStreamException{
    return new Serialized(ns.getName(), sym);
}
}
