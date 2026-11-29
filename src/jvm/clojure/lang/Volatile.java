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

final public class Volatile implements IDeref {

private static final Object LONG_TAG = new Object();
private static final Object DOUBLE_TAG = new Object();

volatile Object val;
volatile long lval;
volatile double dval;

public Volatile(Object val){
  if(val instanceof Long)
    {
    this.lval = ((Long) val).longValue();
    this.val = LONG_TAG;
    }
  else if(val instanceof Double)
    {
    this.dval = ((Double) val).doubleValue();
    this.val = DOUBLE_TAG;
    }
  else
    {
    this.val = val;
    }
}

public Volatile(long val){
  this.lval = val;
  this.val = LONG_TAG;
}

public Volatile(double val){
  this.dval = val;
  this.val = DOUBLE_TAG;
}

public Object deref() {
  Object v = this.val;
  if(v == LONG_TAG)
    return Long.valueOf(this.lval);
  if(v == DOUBLE_TAG)
    return Double.valueOf(this.dval);
  return v;
}

public long derefLong() {
  Object v = this.val;
  if(v == LONG_TAG)
    return this.lval;
  if(v == DOUBLE_TAG)
    return (long) this.dval;
  return RT.longCast(v);
}

public long swapIncLong() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.inc(this.lval);
    this.lval = n;
    return n;
    }
  return RT.longCast(swapInc());
}

public long swapDecLong() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.dec(this.lval);
    this.lval = n;
    return n;
    }
  return RT.longCast(swapDec());
}

public Object reset(Object newval) {
  if(newval instanceof Long)
    {
    this.lval = ((Long) newval).longValue();
    if(this.val != LONG_TAG)
      this.val = LONG_TAG;
    return newval;
    }
  if(newval instanceof Double)
    {
    this.dval = ((Double) newval).doubleValue();
    if(this.val != DOUBLE_TAG)
      this.val = DOUBLE_TAG;
    return newval;
    }
  return this.val = newval;
}

public long reset(long newval) {
  this.lval = newval;
  if(this.val != LONG_TAG)
    this.val = LONG_TAG;
  return newval;
}

public double reset(double newval) {
  this.dval = newval;
  if(this.val != DOUBLE_TAG)
    this.val = DOUBLE_TAG;
  return newval;
}

public Object swapInc() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.inc(this.lval);
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + 1.0;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.inc(v));
}

public Object swapDec() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.dec(this.lval);
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - 1.0;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.dec(v));
}

public Object swapUncheckedInc() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = this.lval + 1L;
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + 1.0;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_inc(v));
}

public Object swapUncheckedDec() {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = this.lval - 1L;
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - 1.0;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_dec(v));
}

public Object swapAdd(long y) {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.add(this.lval, y);
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + y;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.add(v, y));
}

public Object swapAdd(double y) {
  Object v = this.val;
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + y;
    this.dval = n;
    return Double.valueOf(n);
    }
  if(v == LONG_TAG)
    {
    double n = this.lval + y;
    this.dval = n;
    this.val = DOUBLE_TAG;
    return Double.valueOf(n);
    }
  return reset(Numbers.add(v, y));
}

public Object swapAdd(Object y) {
  Object v = this.val;
  if(v == LONG_TAG && y instanceof Long)
    {
    long n = Numbers.add(this.lval, ((Long) y).longValue());
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG && y instanceof Double)
    {
    double n = this.dval + ((Double) y).doubleValue();
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.add(deref(), y));
}

public Object swapSub(long y) {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = Numbers.minus(this.lval, y);
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - y;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.minus(v, y));
}

public Object swapSub(double y) {
  Object v = this.val;
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - y;
    this.dval = n;
    return Double.valueOf(n);
    }
  if(v == LONG_TAG)
    {
    double n = this.lval - y;
    this.dval = n;
    this.val = DOUBLE_TAG;
    return Double.valueOf(n);
    }
  return reset(Numbers.minus(v, y));
}

public Object swapSub(Object y) {
  Object v = this.val;
  if(v == LONG_TAG && y instanceof Long)
    {
    long n = Numbers.minus(this.lval, ((Long) y).longValue());
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG && y instanceof Double)
    {
    double n = this.dval - ((Double) y).doubleValue();
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.minus(deref(), y));
}

public Object swapUncheckedAdd(long y) {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = this.lval + y;
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + y;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_add(v, y));
}

public Object swapUncheckedAdd(double y) {
  Object v = this.val;
  if(v == DOUBLE_TAG)
    {
    double n = this.dval + y;
    this.dval = n;
    return Double.valueOf(n);
    }
  if(v == LONG_TAG)
    {
    double n = this.lval + y;
    this.dval = n;
    this.val = DOUBLE_TAG;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_add(v, y));
}

public Object swapUncheckedAdd(Object y) {
  Object v = this.val;
  if(v == LONG_TAG && y instanceof Long)
    {
    long n = this.lval + ((Long) y).longValue();
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG && y instanceof Double)
    {
    double n = this.dval + ((Double) y).doubleValue();
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_add(deref(), y));
}

public Object swapUncheckedSub(long y) {
  Object v = this.val;
  if(v == LONG_TAG)
    {
    long n = this.lval - y;
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - y;
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_minus(v, y));
}

public Object swapUncheckedSub(double y) {
  Object v = this.val;
  if(v == DOUBLE_TAG)
    {
    double n = this.dval - y;
    this.dval = n;
    return Double.valueOf(n);
    }
  if(v == LONG_TAG)
    {
    double n = this.lval - y;
    this.dval = n;
    this.val = DOUBLE_TAG;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_minus(v, y));
}

public Object swapUncheckedSub(Object y) {
  Object v = this.val;
  if(v == LONG_TAG && y instanceof Long)
    {
    long n = this.lval - ((Long) y).longValue();
    this.lval = n;
    return Long.valueOf(n);
    }
  if(v == DOUBLE_TAG && y instanceof Double)
    {
    double n = this.dval - ((Double) y).doubleValue();
    this.dval = n;
    return Double.valueOf(n);
    }
  return reset(Numbers.unchecked_minus(deref(), y));
}

}
