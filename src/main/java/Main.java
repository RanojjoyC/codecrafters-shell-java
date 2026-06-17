import java.util.*;

public class Main {
    public static void main(String[] args) throws Exception {
        // TODO: Uncomment the code below to pass the first stage
        Scanner sc = new Scanner(System.in);
        while(true){
            System.out.print("$ ");
            String input = sc.nextLine();

            if(input.equals("exit")){
                break;
            }else if(input.startsWith("echo ")){
                System.out.println(input.substring(5));
            }else if(input.startsWith("type ")){
                String rem = input.substring(5);
                if(rem.equals("echo") || rem.equals("exit") || rem.equals("type") || rem.equals("pwd")) {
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
            }else if(input.equals("pwd")){
                System.out.println(System.getProperty("user.dir"));
            }else{
                String[] parts = input.split(" ");
                String command = parts[0];

                String pathEnv = System.getenv("PATH");
                String[] paths = pathEnv.split(java.io.File.pathSeparator);

                java.io.File executable = null;
                for(String path : paths){
                    java.io.File file = new java.io.File(path, command);

                    if(file.exists() && file.canExecute()){
                        executable = file;
                        break;
                    }
                }

                if(executable != null){
                    ProcessBuilder pb = new ProcessBuilder(parts);
                    pb.inheritIO();
                    Process process = pb.start();
                    process.waitFor();
                }else{
                    System.out.println(command + ": command not found");
                }
            }

        }
    }
}
