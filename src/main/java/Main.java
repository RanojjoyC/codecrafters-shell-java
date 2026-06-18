import java.util.*;

public class Main{
    public static void main(String[] args) throws Exception {
        Scanner sc = new Scanner(System.in);
        String currentDir = System.getProperty("user.dir");

        while(true){
            System.out.print("$ ");
            String input = sc.nextLine();

            if(input.equals("exit")){
                break;
            }else{
                List<String> tokens = tokenize(input);
                if(tokens.isEmpty()){
                    continue;
                }

                String cmd = tokens.get(0);

                if(cmd.equals("echo")){
                    StringBuilder sb = new StringBuilder();
                    for(int i = 1; i < tokens.size(); i++){
                        if(i > 1) sb.append(" ");
                        sb.append(tokens.get(i));
                    }
                    System.out.println(sb.toString());
                }else if(cmd.equals("type")){
                    String rem = tokens.size() > 1 ? tokens.get(1) : "";
                    if(rem.equals("echo") || rem.equals("exit") || rem.equals("type") || rem.equals("pwd") || rem.equals("cd")) {
                        System.out.println(rem + " is a shell builtin");
                    }else{
                        String pathEnv = System.getenv("PATH");
                        String[] paths = pathEnv.split(java.io.File.pathSeparator);

                        boolean found = false;
                        for(String path : paths){
                            java.io.File file = new java.io.File(path, rem);

                            if(file.exists() && file.canExecute()){
                                System.out.println(rem + " is " + file.getAbsolutePath());
                                found = true;
                                break;
                            }
                        }
                        if(!found)
                        System.out.println(rem + ": not found");
                    }
                }else if(cmd.equals("pwd")){
                    System.out.println(currentDir);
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
                            currentDir = resolvedPath;
                        }else{
                            System.out.println("cd: " + targetDir + ": No such file or directory");
                        }
                    }catch(java.io.IOException e){
                        System.out.println("cd: " + targetDir + ": No such file or directory");
                    }
                }else{
                    String pathEnv = System.getenv("PATH");
                    String[] paths = pathEnv.split(java.io.File.pathSeparator);

                    java.io.File executable = null;
                    for(String path : paths){
                        java.io.File file = new java.io.File(path, cmd);

                        if(file.exists() && file.canExecute()){
                            executable = file;
                            break;
                        }
                    }

                    if(executable != null){
                        ProcessBuilder pb = new ProcessBuilder(tokens);
                        pb.inheritIO();
                        pb.directory(new java.io.File(currentDir));
                        Process process = pb.start();
                        process.waitFor();
                    }else{
                        System.out.println(cmd + ": command not found");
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