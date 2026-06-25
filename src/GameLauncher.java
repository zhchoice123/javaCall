package src;

import javax.swing.JFrame;

public class GameLauncher {
    public static void main(String[] args) {
        JFrame window = new JFrame();
        window.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        window.setResizable(false);
        window.setTitle("墨影剑心 (Ink Shadow & Sword Heart) - 武林演武场");

        GamePanel gamePanel = new GamePanel();
        window.add(gamePanel);
        window.pack();

        window.setLocationRelativeTo(null); // 居中显示
        window.setVisible(true);

        // 开启游戏主循环
        gamePanel.startGame();
    }
}
