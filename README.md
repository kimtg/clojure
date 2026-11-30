# Clojure (Performance-Optimized Fork)

A fork of [Clojure](https://github.com/clojure/clojure) tracking upstream `master` (`1.13.0-master-SNAPSHOT`) with targeted improvements to **startup time**, **numeric compiler optimization**, and **`volatile!` runtime performance**.

See [readme-original.txt](readme-original.txt) for the original upstream Clojure README.

## Highlights

### Startup Time Optimizations
- **Lazy AOT function instantiation (`Var.LazyRoot` / `Var.bindRootLazy`):** Top-level non-closing `defn`s in AOT-compiled namespaces defer loading and instantiating their `AFunction` classes until first deref or invocation—transparently preserving `Var` semantics (`deref`, `getRawRoot`, `with-redefs`, `alter-var-root`, validators, watches, and thread safety).
- **Deferred metadata, multimethod, and protocol fn loading (`LazyFn`):** Defers AOT class loading for `:inline` / `:inline-arities` metadata functions, `MultiFn.addMethod` (`defmethod`), and `clojure.core/extend` protocol method maps.
- **Deferred `Compiler.<clinit>`:** Moves `COMPILER_LOADER`, compiler dynamic vars (`*source-path*`, `*file*`, `*compile-path*`, `*compile-files*`, `*compiler-options*`), `pushNSandLoader`, and `maybeResolveIn` to `RT`, avoiding eager `Compiler` initialization during AOT startup.
- **Bulk cached `Namespace.referAll`:** Uses transient map batching and a cached immutable snapshot when referring `clojure.core` into fresh namespaces.
- **Lower bootstrap overhead:**
  - Fast `file:` and `jar:` timestamp checks (`ZipEntry.getTimeLocal()` avoids eager `ZoneInfo`/`TzdbZoneRulesProvider` initialization).
  - Lazy default `Var` metadata (`{:name sym :ns ns}`), deferred `tapq` `ArrayBlockingQueue` allocation, empty-classpath fast path in `load-data-readers`, deferred `clojure.core.server` initialization (only when `clojure.server.*` properties are set), and lazy loading of `clojure.spec.alpha` in `clojure.main` and `clojure.java.io` in `slurp`/`spit`.

### Compiler Numeric Inference & Specialization
- **Numeric type inference (`NumericInference`):** Fixed-point solver generating guarded primitive `invokeStatic$prim` / `invokePrim$prim` specializations, with safe fallback on incompatible primitive hints.
- **`LongRange` interval analysis:** Enables provably safe unchecked arithmetic when bounds cannot overflow.
- **Self-call dispatch (`VarBootstrap`):** `invokedynamic` with `Var` `SwitchPoint` invalidation for direct/primitive recursive dispatch while preserving `with-redefs`, dynamic binding, and re-`def` semantics.

### Fast `volatile!` & Stateful Transducers
- **Primitive `long` / `double` fast paths in `clojure.lang.Volatile`:** Tagged `volatile long` / `volatile double` fields, primitive constructors and `reset` overloads, and specialized numeric swap methods (`swapInc`, `swapDec`, `swapAdd`, `swapSub`, unchecked variants, `derefLong`, `swapIncLong`, `swapDecLong`) while preserving strict Java `volatile` visibility semantics.
- **Inlining & macro specialization:** `:inline` metadata for `volatile!`, `vreset!`, `volatile?`, and 1-arity `deref`, plus `vswap!` dispatch to specialized `Volatile` methods (respecting local shadowing and `*unchecked-math*`).
- **Transducer fast paths:** `take`, `drop`, and `take-nth` use primitive `Volatile` long operations when given a `Long` count (and `drop` avoids redundant volatile writes once the counter reaches 0).

## Building & Testing

Requires **Java 17+** (tested on OpenJDK 17, 21, and 25) and **Apache Maven**.

```bash
# Build jars and run full test suite (unit + generative tests)
mvn clean package

# Build jars without running tests
mvn clean package -Dmaven.test.skip=true

# Run tests with direct linking enabled or disabled
mvn -Ptest-direct test
mvn -Ptest-no-direct test
```

On Windows PowerShell:

```powershell
.\make.ps1
```

## Running the REPL

```bash
java -cp target/clojure-1.13.0-master-SNAPSHOT.jar clojure.main
```

Or on Windows PowerShell (with `spec.alpha` and `core.specs.alpha` in `target/`):

```powershell
.\clj.ps1
```

## License

Copyright © Rich Hickey and contributors.

Distributed under the [Eclipse Public License 1.0](epl-v10.html).
