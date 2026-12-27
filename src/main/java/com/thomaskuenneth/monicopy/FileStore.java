/*
 * Copyright 2017 - 2026 Thomas Kuenneth
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.thomaskuenneth.monicopy;

import java.io.File;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

public class FileStore {
    
    private static final Logger LOGGER = Logger.getGlobal();
    public static final int SYMBOLIC_LINKS_INITIAL_CAPACITY = 1000;
    
    private final Pausable callback;
    private final List<File> files;
    private final List<File> symbolicLinks;
    private final List<File> unreadableDirectories = new ArrayList<>();
    
    private long numberOfDirectories;
    
    public FileStore(Pausable callback) {
        this.callback = callback;
        files = new ArrayList<>(200000);
        symbolicLinks = new ArrayList<>(SYMBOLIC_LINKS_INITIAL_CAPACITY);
        numberOfDirectories = 0;
    }

    public long getNumberOfFiles() {
        return files.size();
    }

    public List<File> getSymbolicLinks() {
        return symbolicLinks;
    }

    public long getNumberOfDirectories() {
        return numberOfDirectories;
    }
    
    public List<File> getUnreadableDirectories() {
        return unreadableDirectories;
    }

    public synchronized List<File> fill(File root, List<String> ignores) {
        if (root == null) {
            LOGGER.log(Level.SEVERE, "called fill() with null file");
            return null;
        }
        List<String> ignoredPaths = ignores == null ? List.of() : ignores;
        checkForPause();
        if (root.isDirectory()) {
            addDirectory(root, ignoredPaths);
        } else {
            add(root, ignoredPaths);
        }
        return files;
    }

    private void add(File file, List<String> ignores) {
        checkForPause();
        if (Files.isSymbolicLink(file.toPath())) {
            if (!ignores.contains(file.getAbsolutePath())) {
                symbolicLinks.add(file);
            }
        } else if (file.isDirectory()) {
            addDirectory(file, ignores);
        } else if (file.isFile()) {
            files.add(file);
        }
    }

    private void addDirectory(File directory, List<String> ignores) {
        if (ignores.contains(directory.getAbsolutePath())) {
            return;
        }
        numberOfDirectories += 1;
        File[] children = directory.listFiles();
        if (children == null) {
            unreadableDirectories.add(directory);
            return;
        }
        for (File child : children) {
            add(child, ignores);
        }
    }

    private void checkForPause() {
        if (callback != null) {
            callback.checkForPause();
        }
    }
}
