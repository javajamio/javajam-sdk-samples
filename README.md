# JavaJAM SDK samples

JAM services written in Java with the [JavaJAM SDK](https://javajam.io/docs/sdk/). Copy this project to start your own.

## Counter

[`Counter`](src/main/java/io/javajam/samples/counter/Counter.java) counts the bytes it is sent. Refine returns the length of each work item's payload, and accumulate adds the lengths to a `total` in the service's storage.

[`CounterTest`](src/test/java/io/javajam/samples/counter/CounterTest.java) runs it through the node's own refine and accumulate with `LocalJam`, first as plain Java, then compiled for the PVM.

## Requirements

- Java 25 and Maven 3.9 or newer. Services compile for Java 21; the tests need Java 25 because the testkit runs the JavaJAM node.
- LLVM 18 or newer and `ld.lld`, to compile for the PVM:
  - macOS: `brew install llvm lld`
  - Debian and Ubuntu: `apt install clang-18 llvm-18 lld-18`, or newer

The SDK carries the rest of its tools for Linux and macOS on x86_64 and aarch64.

## Build

```bash
mvn package
```

This runs the tests and writes the service's code blob to `target/counter.jam`.

The `javajam-maven-plugin` builds the blob in the `package` phase. Its settings:

| Setting | Default | |
|---|---|---|
| `service` | | The class that implements `Service`. Required. |
| `name` | the class name in lower case | The name inside the blob |
| `version` | the project version | The version inside the blob |
| `heapSize` | 4 MB | Heap size in bytes. Every call pays for the whole heap. |
| `outputFile` | `target/<name>.jam` | Where to write the blob |
| `skip` | `false` | Skip the build |

Each can also be set on the command line as `jam.<setting>`, for example `-Djam.skip`.

## Deploy

On a development network with the Bootstrap service, `jamt` from [polkajam's releases](https://github.com/paritytech/polkajam-releases) creates the service and sends it work:

```bash
jamt create-service -G 1000000 -g 1000000 target/counter.jam 1000000000
jamt item -G 5000000 -g 5000000 1 hello
```

See [Deploy it](https://javajam.io/docs/sdk/#deploy-it) for starting the network and reading the result.

## License

Apache-2.0
