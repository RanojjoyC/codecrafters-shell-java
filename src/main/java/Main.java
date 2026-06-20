import java.util.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;

public class Main{
    static class Job {
        int number;
        long pid;
        String command;
        Process process;
        Job(int number, long pid, String command, Process process){
            this.number = number;
            this.pid = pid;
            this.command = command;
            this.process = process;
        }
    }

    static void reapJobs(List<Job> jobs){
        List<Job> toRemove = new ArrayList<>();
        for(int i = 0; i < jobs.size(); i++){
            Job job = jobs.get(i);
            if(!job.process.isAlive()){
                String marker = markerFor(jobs, i);
                String statusField = String.format("%-24s", "Done");
                System.out.println("[" + job.number + "]" + marker + "  " + statusField + job.command);
                toRemove.add(job);
            }
        }
        jobs.removeAll(toRemove);
    }

    // Used by the 'jobs' builtin: prints every job in list order (Done or Running),
    // then removes the Done ones. Unlike reapJobs, this also prints still-running jobs,
    // and prints to the given stream rather than always System.out.
    static void printJobs(List<Job> jobs, PrintStream out){
        List<Job> toRemove = new ArrayList<>();
        for(int i = 0; i < jobs.size(); i++){
            Job job = jobs.get(i);
            String marker = markerFor(jobs, i);
            if(job.process.isAlive()){
                String statusField = String.format("%-24s", "Running");
                out.println("[" + job.number + "]" + marker + "  " + statusField + job.command + " &");
            }else{
                String statusField = String.format("%-24s", "Done");
                out.println("[" + job.number + "]" + marker + "  " + statusField + job.command);
                toRemove.add(job);
            }
        }
        jobs.removeAll(toRemove);
    }

    static String markerFor(List<Job> jobs, int i){
        if(i == jobs.size() - 1){
            return "+";
        }else if(i == jobs.size() - 2){
            return "-";
        }else{
            return " ";
        }
    }

    static File resolveFile(String name, String currentDir){
        File f = new File(name);
        return f.isAbsolute() ? f : new File(currentDir, name);
    }

    static int nextJobNumber(List<Job> jobs){
        if(jobs.isEmpty()){
            return 1;
        }
        int max = 0;
        for(Job job : jobs){
            if(job.number > max){
                max = job.number;
            }
        }
        return max + 1;
    }

    static boolean isBuiltin(String cmd){
        return cmd.equals("echo") || cmd.equals("type") || cmd.equals("pwd")
            || cmd.equals("jobs") || cmd.equals("cd") || cmd.equals("exit");
    }

    // Runs a builtin command using the *current* System.out/System.err/System.in
    // (the caller is responsible for redirecting those before calling, if needed).
    // currentDirRef holds the shell's current directory so 'cd' can mutate it.
    static void runBuiltin(List<String> tokens, AtomicReference<String> currentDirRef, List<Job> jobs, PrintStream out, PrintStream err){
        String cmd = tokens.get(0);
        String currentDir = currentDirRef.get();

        if(cmd.equals("echo")){
            StringBuilder sb = new StringBuilder();
            for(int i = 1; i < tokens.size(); i++){
                if(i > 1) sb.append(" ");
                sb.append(tokens.get(i));
            }
            out.println(sb.toString());
        }else if(cmd.equals("type")){
            String rem = tokens.size() > 1 ? tokens.get(1) : "";
            if(rem.equals("echo") || rem.equals("exit") || rem.equals("type") || rem.equals("pwd") || rem.equals("cd") || rem.equals("jobs")) {
                out.println(rem + " is a shell builtin");
            }else{
                String pathEnv = System.getenv("PATH");
                String[] paths = pathEnv.split(java.io.File.pathSeparator);

                boolean found = false;
                for(String path : paths){
                    java.io.File file = new java.io.File(path, rem);
                    if(file.exists() && file.canExecute()){
                        out.println(rem + " is " + file.getAbsolutePath());
                        found = true;
                        break;
                    }
                }
                if(!found)
                out.println(rem + ": not found");
            }
        }else if(cmd.equals("pwd")){
            out.println(currentDir);
        }else if(cmd.equals("jobs")){
            printJobs(jobs, out);
        }else if(cmd.equals("cd")){
            String targetDir = tokens.size() > 1 ? tokens.get(1) : "";

            if(targetDir.equals("~"))
            targetDir = System.getenv("HOME");

            java.io.File dir;
            if(targetDir.startsWith("/")){
                dir = new java.io.File(targetDir);
            }else{
                dir = new java.io.File(currentDir, targetDir);
            }

            try{
                String resolvedPath = dir.getCanonicalPath();
                java.io.File resolvedDir = new java.io.File(resolvedPath);
                if(resolvedDir.exists() && resolvedDir.isDirectory()){
                    currentDirRef.set(resolvedPath);
                }else{
                    err.println("cd: " + targetDir + ": No such file or directory");
                }
            }catch(java.io.IOException e){
                err.println("cd: " + targetDir + ": No such file or directory");
            }
        }
    }

    static Thread pump(InputStream in, OutputStream out, boolean closeOut){
        Thread t = new Thread(() -> {
            try{
                byte[] buf = new byte[8192];
                int len;
                while((len = in.read(buf)) != -1){
                    out.write(buf, 0, len);
                    out.flush();
                }
            }catch(IOException ignored){
            }finally{
                if(closeOut) try{ out.close(); }catch(IOException ignored){}
            }
        });
        t.start();
        return t;
    }

    static File findExecutable(String cmd){
        String pathEnv = System.getenv("PATH");
        if(pathEnv == null) return null;
        String[] paths = pathEnv.split(java.io.File.pathSeparator);
        for(String path : paths){
            java.io.File file = new java.io.File(path, cmd);
            if(file.exists() && file.canExecute()){
                return file;
            }
        }
        return null;
    }

    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        AtomicReference<String> currentDirRef = new AtomicReference<>(System.getProperty("user.dir"));
        List<Job> jobs = new ArrayList<>();

        while(true){
            reapJobs(jobs);
            System.out.print("$ ");
            String input = sc.nextLine();
            String currentDir = currentDirRef.get();

            if(input.equals("exit")){
                break;
            }else{
                List<String> tokens = tokenize(input);
                if(tokens.isEmpty()){
                    continue;
                }

                String outputFile = null;
                String errorFile = null;
                int redirectIndex = -1;
                boolean appendOutput = false;
                boolean appendError = false;
                for(int i = 0; i < tokens.size(); i++){
                    String t = tokens.get(i);
                    if(t.equals(">") || t.equals("1>")){
                        redirectIndex = i;
                        if(i + 1 < tokens.size()){
                            outputFile = tokens.get(i + 1);
                        }
                        appendOutput = false;
                        break;
                    }

                    if(t.equals(">>") || t.equals("1>>")){
                        redirectIndex = i;
                        if(i + 1 < tokens.size()){
                            outputFile = tokens.get(i + 1);
                        }
                        appendOutput = true;
                        break;
                    }

                    if(t.equals("2>")){
                        redirectIndex = i;
                        if(i+1 < tokens.size()){
                            errorFile = tokens.get(i+1);
                        }
                        appendError = false;
                        break;
                    }

                    if(t.equals("2>>")){
                        redirectIndex = i;
                        if(i+1 < tokens.size()){
                            errorFile = tokens.get(i+1);
                        }
                        appendError = true;
                        break;
                    }
                }

                if(redirectIndex != -1){
                    tokens = new ArrayList<>(tokens.subList(0, redirectIndex));
                }

                if(tokens.isEmpty()){
                    continue;
                }

                boolean background = false;
                if(tokens.get(tokens.size() - 1).equals("&")){
                    background = true;
                    tokens = new ArrayList<>(tokens.subList(0, tokens.size() - 1));
                }

                String jobCommandText = String.join(" ", tokens);

                if(tokens.isEmpty()){
                    continue;
                }

                String cmd = tokens.get(0);

                PrintStream originalOut = System.out;
                PrintStream fileOut = null;

                PrintStream originalErr = System.err;
                PrintStream fileErr = null;

                try{
                    if(outputFile != null){
                        java.io.File outFile = resolveFile(outputFile, currentDir);
                        fileOut = new PrintStream(new FileOutputStream(outFile, appendOutput));
                        System.setOut(fileOut);
                    }

                    if(errorFile != null){
                        File errFile = resolveFile(errorFile, currentDir);
                        fileErr = new PrintStream(new FileOutputStream(errFile, appendError));
                        System.setErr(fileErr);
                    }

                    if(tokens.contains("|")){
                        List<List<String>> segs = new ArrayList<>();
                        int start = 0;
                        for(int i = 0; i <= tokens.size(); i++){
                            if(i == tokens.size() || tokens.get(i).equals("|")){
                                segs.add(new ArrayList<>(tokens.subList(start, i)));
                                start = i + 1;
                            }
                        }

                        int n = segs.size();
                        InputStream[] in = new InputStream[n];
                        OutputStream[] out = new OutputStream[n];
                        in[0] = System.in;
                        out[n - 1] = System.out;
                        for(int i = 0; i < n - 1; i++){
                            PipedOutputStream po = new PipedOutputStream();
                            in[i + 1] = new PipedInputStream(po);
                            out[i] = po;
                        }
                        OutputStream pErr = System.err;

                        List<Process> procs = new ArrayList<>();
                        List<Thread> threads = new ArrayList<>();
                        for(int i = 0; i < n; i++){
                            List<String> seg = segs.get(i);
                            String segCmd = seg.get(0);
                            boolean last = (i == n - 1);

                            if(isBuiltin(segCmd)){
                                OutputStream segOut = out[i];
                                PrintStream ps = new PrintStream(segOut, true);
                                Thread t = new Thread(() -> {
                                    runBuiltin(seg, currentDirRef, jobs, ps, new PrintStream(pErr, true));
                                    if(!last) try{ segOut.close(); }catch(IOException ignored){}
                                });
                                threads.add(t);
                                t.start();
                            }else if(findExecutable(segCmd) == null){
                                System.err.println(segCmd + ": command not found");
                                if(!last) try{ out[i].close(); }catch(IOException ignored){}
                            }else{
                                ProcessBuilder pb = new ProcessBuilder(seg).directory(new File(currentDir));
                                if(i == 0) pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                                Process p = pb.start();
                                procs.add(p);
                                if(i != 0) threads.add(pump(in[i], p.getOutputStream(), true));
                                threads.add(pump(p.getInputStream(), out[i], !last));
                                threads.add(pump(p.getErrorStream(), pErr, false));
                            }
                        }

                        Runnable waitAll = () -> {
                            // Wait for downstream processes first (in pipeline order); once a process
                            // exits, kill anything still feeding it so upstream commands like
                            // "tail -f" don't hang forever waiting for input no one will read.
                            for(int idx = procs.size() - 1; idx >= 0; idx--){
                                Process p = procs.get(idx);
                                try{ p.waitFor(); }catch(InterruptedException ignored){}
                                for(int j = 0; j < idx; j++){
                                    procs.get(j).destroy();
                                }
                            }
                            for(Thread t : threads) try{ t.join(); }catch(InterruptedException ignored){}
                        };

                        if(background && !procs.isEmpty()){
                            Process last = procs.get(procs.size() - 1);
                            int jobNumber = nextJobNumber(jobs);
                            jobs.add(new Job(jobNumber, last.pid(), jobCommandText, last));
                            System.out.println("[" + jobNumber + "] " + last.pid());
                            new Thread(waitAll).start();
                        }else{
                            waitAll.run();
                        }
                    }else if(isBuiltin(cmd)){
                        runBuiltin(tokens, currentDirRef, jobs, System.out, System.err);
                    }else{
                        java.io.File executable = findExecutable(cmd);

                        if(executable != null){
                            ProcessBuilder pb = new ProcessBuilder(tokens);
                            pb.directory(new java.io.File(currentDir));

                            if(outputFile != null){
                                java.io.File outFile = resolveFile(outputFile, currentDir);
                                if(appendOutput){
                                    pb.redirectOutput(ProcessBuilder.Redirect.appendTo(outFile));
                                }else{
                                    pb.redirectOutput(outFile);
                                }
                            }else{
                                pb.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                            }

                            if(errorFile != null){
                                java.io.File errFile = resolveFile(errorFile, currentDir);
                                if(appendError){
                                    pb.redirectError(ProcessBuilder.Redirect.appendTo(errFile));
                                }else{
                                    pb.redirectError(errFile);
                                }
                            }else{
                                pb.redirectError(ProcessBuilder.Redirect.INHERIT);
                            }

                            pb.redirectInput(ProcessBuilder.Redirect.INHERIT);
                            Process process = pb.start();
                            if(background){
                                int jobNumber = nextJobNumber(jobs);
                                jobs.add(new Job(jobNumber, process.pid(), jobCommandText, process));
                                System.out.println("[" + jobNumber + "] " + process.pid());
                            }else{
                                process.waitFor();
                            }
                        }else{
                            System.err.println(cmd + ": command not found");
                        }
                    }
                }finally{
                    if(fileOut != null){
                        System.setOut(originalOut);
                        fileOut.close();
                    }

                    if(fileErr != null){
                        System.setErr(originalErr);
                        fileErr.close();
                    }
                }
            }
        }
    }

    private static List<String> tokenize(String input){
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingleQuotes = false;
        boolean inDoubleQuotes = false;
        boolean tokenStarted = false;

        for(int i=0;i<input.length();i++){
            char c = input.charAt(i);

            if(inSingleQuotes){
                if(c == '\'')
                inSingleQuotes = false;
                else
                current.append(c);
            }else if(inDoubleQuotes){
                if(c=='"')
                inDoubleQuotes = false;
                else if(c=='\\' && i+1 < input.length() && (input.charAt(i+1) == '"' || input.charAt(i+1) == '\\')){
                    i++;
                    current.append(input.charAt(i));
                }
                else
                current.append(c);
            }else{
                if(c=='\\'){
                    if(i+1 < input.length()){
                        i++;
                        current.append(input.charAt(i));
                        tokenStarted = true;
                    }
                }else if(c == '\''){
                    inSingleQuotes = true;
                    tokenStarted = true;
                }else if(c == ' ' || c == '\t'){
                    if(tokenStarted){
                        tokens.add(current.toString());
                        current.setLength(0);
                        tokenStarted = false;
                    }
                }else if(c=='"'){
                    inDoubleQuotes = true;
                    tokenStarted = true;
                }
                else{
                    current.append(c);
                    tokenStarted = true;
                }
            }
        }

        if(tokenStarted)
        tokens.add(current.toString());

        return tokens;
    }
}