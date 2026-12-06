package com.webry.agentstack.Adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.webry.agentstack.Models.SmsModel;
import com.webry.agentstack.R;

import java.util.List;

public class SmsAdapter extends RecyclerView.Adapter<SmsAdapter.SmsViewHolder> {

    private final Context context;
    private final List<SmsModel> smsList;

    public SmsAdapter(Context context, List<SmsModel> smsList) {
        this.context = context;
        this.smsList = smsList;
    }

    @NonNull
    @Override
    public SmsViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.sms_item, parent, false);
        return new SmsViewHolder(view);
    }


    @Override
    public void onBindViewHolder(@NonNull SmsViewHolder holder, int position) {
        SmsModel sms = smsList.get(position);

        holder.tvNumber.setText(sms.getNumber());
        holder.tvSim.setText(sms.getSim());
        holder.tvMessage.setText("Message: " + sms.getSms());
//        holder.tvStatus.setText("Status: " + (sms.getStatus() == 1 ? "Sent" : "Pending"));
        holder.tvStatus.setText("Status: Sent");
    }

    @Override
    public int getItemCount() {
        return smsList.size();
    }

    public static class SmsViewHolder extends RecyclerView.ViewHolder {
        TextView tvNumber, tvSim, tvMessage, tvStatus, tvDate;

        public SmsViewHolder(@NonNull View itemView) {
            super(itemView);
            tvNumber = itemView.findViewById(R.id.tvNumber);
            tvSim = itemView.findViewById(R.id.tvSim);
            tvMessage = itemView.findViewById(R.id.tvMessage);
            tvStatus = itemView.findViewById(R.id.tvStatus);
        }
    }
}
