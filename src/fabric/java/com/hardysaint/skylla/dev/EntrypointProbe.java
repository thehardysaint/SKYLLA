package com.hardysaint.skylla.dev;

import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Instantiates every entrypoint declared in {@code fabric.mod.json} exactly the way Fabric does.
 *
 * <p>Run by {@code ./gradlew checkClientEntrypoints} inside Loom's <em>client</em> runtime, because a
 * dedicated-server test run never touches the {@code client} entrypoint. That gap is what let v0.3.6 ship
 * a jar that crashed on launch for every player:</p>
 *
 * <pre>
 * java.lang.IllegalAccessException: class …DefaultLanguageAdapter cannot access a member of class
 * com.hardysaint.skylla.client.SkyllaFabricClient with modifiers "private"
 * </pre>
 *
 * <p>The probe does not start a game. It only performs the step the loader performs at boot: resolve the
 * class, require a public no-argument constructor, and call {@code Constructor.newInstance}. A test source
 * set would be the tidier home for this, but the client classes only exist on the {@code main} runtime
 * classpath of the Fabric target, so it ships as a {@code dev} class that no entrypoint references.</p>
 *
 * <p>Deliberately dependency-free JSON scanning: the mod declares no JSON library of its own, and adding
 * one to the shipped runtime for a CI probe would be a poor trade.</p>
 */
public final class EntrypointProbe {

    private static final Pattern ENTRYPOINT_CLASS = Pattern.compile("\"([a-zA-Z_$][\\w$.]*(?:::\\w+)?)\"");

    private EntrypointProbe() {
    }

    public static void main(final String[] args) throws Exception {
        if (args.length < 1) {
            System.err.println("usage: EntrypointProbe <fabric.mod.json>");
            System.exit(2);
        }
        Path metadata = Path.of(args[0]);
        List<String> classes = entrypointClasses(Files.readString(metadata, StandardCharsets.UTF_8));
        if (classes.isEmpty()) {
            fail("no entrypoints found in " + metadata);
        }

        int checked = 0;
        List<String> failures = new ArrayList<>();
        for (String className : classes) {
            try {
                probe(className);
                System.out.println("ok    " + className);
                checked++;
            } catch (ReflectiveOperationException | LinkageError ex) {
                Throwable cause = ex.getCause() != null ? ex.getCause() : ex;
                failures.add(className + " -> " + cause.getClass().getName() + ": " + cause.getMessage());
                System.out.println("FAIL  " + className + " -> " + cause.getMessage());
            }
        }

        System.out.println();
        System.out.println("entrypoints constructed: " + checked + "/" + classes.size());
        if (!failures.isEmpty()) {
            fail(String.join("\n", failures));
        }
    }

    /** Every entrypoint class name in the file, including a {@code ::method} suffix stripped off. */
    static List<String> entrypointClasses(final String json) {
        int start = json.indexOf("\"entrypoints\"");
        if (start < 0) {
            return List.of();
        }
        int end = json.indexOf("\"accessWidener\"", start);
        String block = end > start ? json.substring(start, end) : json.substring(start);
        List<String> classes = new ArrayList<>();
        Matcher matcher = ENTRYPOINT_CLASS.matcher(block);
        while (matcher.find()) {
            String value = matcher.group(1);
            // Skip JSON keys (`"main"`, `"client"`, `"fabric-gametest"`); they have no package separator.
            if (!value.contains(".")) {
                continue;
            }
            String cls = value.split("::", 2)[0];
            if (!classes.contains(cls)) {
                classes.add(cls);
            }
        }
        return classes;
    }

    /**
     * What {@code DefaultLanguageAdapter.create} does: resolve, inspect the constructor, then call it.
     */
    static void probe(final String className) throws ReflectiveOperationException {
        Class<?> type = Class.forName(className, false, EntrypointProbe.class.getClassLoader());
        if (!Modifier.isPublic(type.getModifiers())) {
            throw new IllegalAccessException(className + " is not public");
        }
        if (Modifier.isAbstract(type.getModifiers())) {
            throw new InstantiationException(className + " is abstract");
        }
        Constructor<?> constructor = type.getDeclaredConstructor();
        if (!Modifier.isPublic(constructor.getModifiers())) {
            // The loader calls newInstance on a normally resolved constructor, so a non-public one throws:
            // this is the exact 0.3.6 crash, reproduced here without needing a player.
            throw new IllegalAccessException(className + " constructor has modifiers \""
                    + Modifier.toString(constructor.getModifiers()) + "\"");
        }
        Object instance = constructor.newInstance();
        if (instance == null) {
            throw new InstantiationException(className + " constructed to null");
        }
    }

    private static void fail(final String message) {
        System.err.println("::error::Fabric entrypoint check failed: " + message);
        System.exit(1);
    }
}
