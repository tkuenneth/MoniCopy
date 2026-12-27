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
import java.util.Iterator;
import java.util.List;
import java.util.TreeSet;

public class FolderMap {

    private final TreeSet<File> parents = new TreeSet<>();

    public void fill(File base, List<String> ignores) {
        parents.clear();
        if (base.isDirectory()) {
            add(base, ignores);
        }
    }

    public Iterator<File> getIterator() {
        return parents.descendingIterator();
    }

    private void add(File directory, List<String> ignores) {
        if (ignores.contains(directory.getAbsolutePath())) {
            return;
        }
        parents.add(directory);
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory() && !Files.isSymbolicLink(child.toPath())) {
                add(child, ignores);
            }
        }
    }
}
