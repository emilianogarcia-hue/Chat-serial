import com.fazecast.jSerialComm.SerialPort;
import java.io.*;
import java.nio.charset.StandardCharsets;

/**
 * Chat por puerto serial entre dos computadoras (FT232RL / CP2102).
 * Uso:   java ChatSerial                 -> lista los puertos disponibles
 *        java ChatSerial <puerto> [baud] -> se conecta (ej. COM3 o /dev/ttyUSB0)
 * Comandos: /ping (mide ida y vuelta), /salir
 */
public class ChatSerial {

    public static void main(String[] args) throws Exception {

        // 1) Sin argumentos: mostrar qué puertos ve la computadora
        if (args.length < 1) {
            System.out.println("Puertos disponibles:");
            for (SerialPort p : SerialPort.getCommPorts()) {
                System.out.println("  " + p.getSystemPortName() + "  ->  " + p.getDescriptivePortName());
            }
            System.out.println("Uso: java ChatSerial <puerto> [baudios]");
            return;
        }

        // 2) Configurar el puerto: velocidad, 8 bits de datos, 1 bit de paro, sin paridad (8N1)
        int baud = args.length > 1 ? Integer.parseInt(args[1]) : 9600;
        SerialPort puerto = SerialPort.getCommPort(args[0]);
        puerto.setComPortParameters(baud, 8, SerialPort.ONE_STOP_BIT, SerialPort.NO_PARITY);
        puerto.setComPortTimeouts(SerialPort.TIMEOUT_READ_BLOCKING, 0, 0); // leer espera hasta que llegue algo

        if (!puerto.openPort()) {
            System.out.println("No se pudo abrir " + args[0] + " (¿nombre correcto? ¿otro programa lo usa?)");
            return;
        }
        System.out.println("Conectado a " + args[0] + " a " + baud + " baudios.");
        System.out.println("Escribe y presiona Enter. /ping mide latencia, /salir termina.");

        // 3) Flujos de texto sobre el puerto: lo que escribimos sale por TX, lo que leemos entra por RX
        BufferedReader entrada = new BufferedReader(
                new InputStreamReader(puerto.getInputStream(), StandardCharsets.UTF_8));
        PrintWriter salida = new PrintWriter(
                new OutputStreamWriter(puerto.getOutputStream(), StandardCharsets.UTF_8), true);

        // 4) Hilo receptor: escucha todo el tiempo lo que manda la otra PC
        Thread receptor = new Thread(() -> {
            try {
                String linea;
                while ((linea = entrada.readLine()) != null) {
                    if (linea.startsWith("PING ")) {
                        // La otra PC pide eco: le regresamos su mismo número
                        salida.println("PONG " + linea.substring(5));
                    } else if (linea.startsWith("PONG ")) {
                        // Regresó nuestro ping: restamos el tiempo de salida
                        long t0 = Long.parseLong(linea.substring(5).trim());
                        double ms = (System.nanoTime() - t0) / 1_000_000.0;
                        System.out.printf("[ping] ida y vuelta: %.2f ms%n", ms);
                    } else {
                        System.out.println("[otra PC]: " + linea);
                    }
                }
            } catch (IOException e) {
                System.out.println("Conexión cerrada.");
            }
        });
        receptor.setDaemon(true);
        receptor.start();

        // 5) Hilo principal: lee el teclado y lo envía
        BufferedReader teclado = new BufferedReader(new InputStreamReader(System.in));
        String msg;
        while ((msg = teclado.readLine()) != null) {
            if (msg.equals("/salir")) break;
            if (msg.equals("/ping")) salida.println("PING " + System.nanoTime());
            else salida.println(msg);
        }

        puerto.closePort();
        System.out.println("Puerto cerrado.");
    }
}